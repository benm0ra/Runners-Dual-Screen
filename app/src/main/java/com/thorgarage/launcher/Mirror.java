package com.thorgarage.launcher;

import android.app.Activity;
import android.graphics.*;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Base64;
import android.view.Gravity;
import android.view.PixelCopy;
import android.view.Surface;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;

import java.io.ByteArrayOutputStream;
import java.lang.ref.WeakReference;

/**
 * Shows the game's own map and gauges on the phone. It copies finished frames from the game's surface, so the game doesn't
 * know. Nothing runs while it's hidden, and it copies one small strip 15 times a second, because every copy takes a little
 * time from the graphics chip. The map is redrawn in the phone's own style.
 */
public final class Mirror {
    private static final long EVERY = 66;
    private static final int LONG_SIDE = 640, STRIP = 960;
    private static volatile WeakReference<SurfaceView> source = new WeakReference<>(null);

    private final Activity on;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private HandlerThread thread;
    private Handler work;
    private volatile SurfaceView view;
    private volatile int round;
    /** Where Night-Runners draws its map and gauges, from 0 to 1, measured on real pictures of the game. */
    static final RectF MAP = new RectF(.036f, .463f, .180f, .720f), GAUGES = new RectF(.793f, .546f, .977f, .886f);
    /** The game's arrow sits here on the map, and only while you drive. */
    private static final RectF ARROW = new RectF(.095f, .590f, .121f, .660f);
    static final int LCD = 0xffb7b1ea, INK = 0xff17123c, RED = 0xffd01040;

    /** What one showing copies. It never changes, so a tap can't pull it away from under the thread that draws. */
    private static final class Job {
        final RectF area;
        final RectF[] parts;
        final boolean own;
        boolean driving, plain; // only the drawing thread uses these
        long seenAt;
        Job(RectF chosen, String which) {
            own = chosen == null;
            parts = !own ? new RectF[] {chosen} : which.equals("map") ? new RectF[] {MAP} : which.equals("gauges") ? new RectF[] {GAUGES} : new RectF[] {MAP, GAUGES};
            area = new RectF(own ? MAP : chosen); // the map is always in it, because its arrow says whether you're driving
            for (RectF p : parts) area.union(p);
        }
    }
    private String shown = "";
    private Bitmap picture;
    private int fails, copies;
    private long spent;

    Mirror(Activity on) { this.on = on; }

    /** The view the game draws in, for as long as it's on screen. */
    public static void source(SurfaceView v) { source = new WeakReference<>(v); }

    static Rect part(RectF a, int w, int h) {
        int l = Math.max(0, Math.min(w - 2, Math.round(a.left * w))), t = Math.max(0, Math.min(h - 2, Math.round(a.top * h)));
        return new Rect(l, t, Math.max(l + 2, Math.min(w, Math.round(a.right * w))), Math.max(t + 2, Math.min(h, Math.round(a.bottom * h))));
    }

    /**
     * Where on the phone, in pixels, and which parts of the game, from 0 to 1, side by side. With none, it's the map and the
     * gauges, or only one of them. On the UI thread.
     */
    void show(Rect at, RectF chosen, String which) {
        String now = at + " " + chosen + which;
        if (now.equals(shown)) return;
        hide();
        if (at.width() < 20 || at.height() < 20) return;
        shown = now;
        final Job job = new Job(chosen, which);
        if (thread == null) { thread = new HandlerThread("Mirror", android.os.Process.THREAD_PRIORITY_BACKGROUND); thread.start(); work = new Handler(thread.getLooper()); }
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(at.width(), at.height(), Gravity.TOP | Gravity.LEFT);
        p.leftMargin = at.left;
        p.topMargin = at.top;
        view = new SurfaceView(on); // its own surface, so the page behind isn't drawn again for every picture
        view.setZOrderOnTop(true);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        on.addContentView(view, p);
        fails = copies = 0;
        spent = 0;
        final int mine = ++round;
        work.post(() -> next(mine, job));
    }

    void hide() {
        round++;
        shown = "";
        if (view == null) return;
        ((android.view.ViewGroup) view.getParent()).removeView(view);
        view = null;
        if (copies > 0) RunLog.note("Picture on the phone: " + copies + " copies, " + spent / copies + " ms each");
    }

    void close() { hide(); if (thread != null) thread.quitSafely(); thread = null; }

    private void next(final int mine, final Job job) {
        if (mine != round) return;
        final SurfaceView from = source.get(), to = view;
        final Surface s = from == null ? null : from.getHolder().getSurface();
        if (s == null || !s.isValid() || to == null || !to.getHolder().getSurface().isValid()) { work.postDelayed(() -> next(mine, job), 300); return; }
        if (from.getWidth() < 2 || from.getHeight() < 2) {
            work.postDelayed(() -> next(mine, job), 300);
            return;
        }
        final long began = android.os.SystemClock.elapsedRealtime();
        try {
            Rect size = from.getHolder().getSurfaceFrame(), part = part(job.own ? game(job.area, size.width(), size.height()) : job.area, size.width(), size.height());
            float k = Math.min(1f, STRIP / (float) Math.max(part.width(), part.height()));
            int w = Math.max(2, Math.round(part.width() * k)), h = Math.max(2, Math.round(part.height() * k));
            if (picture == null || picture.getWidth() != w || picture.getHeight() != h) picture = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            picture.setHasAlpha(false);
            PixelCopy.request(s, part, picture, result -> {
                if (mine != round) return;
                long took = android.os.SystemClock.elapsedRealtime() - began;
                if (result == PixelCopy.SUCCESS) { fails = 0; spent += took; if (++copies == 1) RunLog.note("Picture on the phone works: " + part.width() + "x" + part.height() + ", first copy " + took + " ms"); if (job.own) look(job); draw(to, job); }
                else if (++fails == 30) failed(mine, result);
                // Include analysis and drawing in the budget. Leave the renderer
                // breathing room when a copy is slow instead of polling again in 10 ms.
                long elapsed = android.os.SystemClock.elapsedRealtime() - began;
                long delay = fails > 0 || job.own && !job.driving ? 300 : EVERY;
                work.postDelayed(() -> next(mine, job), Math.max(Math.min(elapsed, 100), delay - elapsed));
            }, work);
        } catch (IllegalArgumentException | IllegalStateException e) { // the surface went away in between
            if (++fails == 30) failed(mine, -1);
            work.postDelayed(() -> next(mine, job), 300);
        }
    }

    private void failed(int mine, int code) {
        RunLog.note("Picture on the phone doesn't work, code " + code);
        ui.post(() -> { if (mine == round) { hide(); ((Screen) on).send("mirrorError", "The game's picture can't be copied here. It may work with a different graphics driver."); } });
    }

    /** The game is a wide picture. On the squarer bottom screen it has black bars above and below, so its parts are nearer to the middle. */
    static RectF game(RectF p, int w, int h) {
        float gw = Math.min(w, h * 16 / 9f) / w, gh = Math.min(h, w * 9 / 16f) / h, x = (1 - gw) / 2, y = (1 - gh) / 2;
        return new RectF(x + p.left * gw, y + p.top * gh, x + p.right * gw, y + p.bottom * gh);
    }

    /** A part of the game as a place in the copied picture. */
    private Rect in(RectF area, RectF p) {
        float w = picture.getWidth() / area.width(), h = picture.getHeight() / area.height();
        return part(new RectF((p.left - area.left) * w / picture.getWidth(), (p.top - area.top) * h / picture.getHeight(), (p.right - area.left) * w / picture.getWidth(), (p.bottom - area.top) * h / picture.getHeight()), picture.getWidth(), picture.getHeight());
    }

    /** Is the map there, and is it dark enough behind it to tell the roads from the scenery? */
    private void look(Job job) {
        Rect r = in(job.area, ARROW);
        int[] px = new int[r.width() * r.height()];
        picture.getPixels(px, 0, r.width(), r.left, r.top, r.width(), r.height());
        long now = android.os.SystemClock.elapsedRealtime();
        if (isArrow(px)) job.seenAt = now;
        job.driving = job.seenAt > 0 && now - job.seenAt < 1500; // a shake of the picture doesn't count as stopping
        if (!job.driving) return;
        r = in(job.area, MAP);
        int ink = 0, all = 0;
        for (int y = r.top; y < r.bottom; y += 5) for (int x = r.left; x < r.right; x += 5) { all++; if ((picture.getPixel(x, y) & 255) > 115) ink++; }
        job.plain = tooBright(ink / (float) Math.max(1, all), job.plain);
    }

    /** Between 4 and 25 in 100 are the arrow's orange. An orange picture without a map has far more. */
    static boolean isArrow(int[] px) {
        int n = 0;
        for (int c : px) { int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255; if (r > 110 && r - b > 70 && g > r * .5f && g < r * .8f) n++; }
        return n > px.length * .04f && n < px.length * .25f;
    }

    /** On real pictures, roads and signs cover 1 to 5% of the map. A lit wall behind it makes that 32%. */
    static boolean tooBright(float share, boolean before) { return share > (before ? .10f : .16f); }

    private final Paint smooth = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG), roads = new Paint(Paint.FILTER_BITMAP_FLAG), pen = new Paint(Paint.ANTI_ALIAS_FLAG), tint = new Paint();
    {
        // Roads and signs are grey, and the world behind them is mostly orange or dark. So blue alone tells them apart: more blue, more ink.
        float k = -5.2f, t = 255 + 88 * 5.2f;
        roads.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(new float[] {0, 0, k, 0, t, 0, 0, k, 0, t, 0, 0, k, 0, t, 0, 0, 0, 1, 0})));
        tint.setColor(LCD);
        tint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.MULTIPLY));
        pen.setTypeface(Typeface.MONOSPACE);
        pen.setTextAlign(Paint.Align.CENTER);
    }

    private void draw(SurfaceView to, Job job) {
        picture.setPixel(0, 0, picture.getPixel(0, 0)); // tells Android that the pixels changed
        Canvas c = null;
        try {
            c = to.getHolder().getSurface().lockHardwareCanvas();
            int W = c.getWidth(), H = c.getHeight(), n = job.parts.length;
            c.drawColor(LCD);
            if (job.own && !job.driving) {
                pen.setColor(INK); pen.setStyle(Paint.Style.FILL); pen.setTextSize(H * .07f);
                c.drawText("Map and gauges", W / 2f, H * .47f, pen);
                c.drawText("show while you drive", W / 2f, H * .57f, pen);
                return;
            }
            boolean across = W >= H;
            for (int i = 0; i < n; i++) {
                float cw = across ? W / (float) n : W, ch = across ? H : H / (float) n, cx = across ? cw * (i + .5f) : W / 2f, cy = across ? H / 2f : ch * (i + .5f);
                Rect src = in(job.area, job.parts[i]);
                float k = Math.min(cw / src.width(), ch / src.height()) * .97f, w = src.width() * k / 2, h = src.height() * k / 2;
                RectF dst = new RectF(cx - w, cy - h, cx + w, cy + h);
                if (job.parts[i] == MAP) map(c, src, dst, job.plain); else c.drawBitmap(picture, src, dst, smooth);
            }
        } catch (IllegalArgumentException | IllegalStateException ignored) { // the phone page closed
        } finally { if (c != null) try { to.getHolder().getSurface().unlockCanvasAndPost(c); } catch (RuntimeException ignored) {} }
    }

    private void map(Canvas c, Rect src, RectF d, boolean plain) {
        float cx = d.centerX(), cy = d.centerY(), r = Math.min(d.width(), d.height()) / 2 * .98f, s = d.width();
        Path p = new Path();
        p.addCircle(cx, cy, r, Path.Direction.CW);
        c.save();
        c.clipPath(p);
        c.drawBitmap(picture, src, d, plain ? smooth : roads);
        if (!plain) c.drawRect(d, tint);
        c.restore();
        pen.setColor(INK); pen.setStyle(Paint.Style.STROKE); pen.setStrokeWidth(s * .011f);
        c.drawCircle(cx, cy, r, pen);
        if (plain) return; // the game's own arrow is in the picture
        p.rewind();
        p.moveTo(d.left + s * .5f, d.top + d.height() * .555f);
        p.lineTo(d.left + s * .445f, d.top + d.height() * .685f);
        p.lineTo(d.left + s * .5f, d.top + d.height() * .655f);
        p.lineTo(d.left + s * .555f, d.top + d.height() * .685f);
        p.close();
        pen.setColor(RED); pen.setStyle(Paint.Style.FILL);
        c.drawPath(p, pen);
    }

    /** One still of the whole screen, to choose a part of. */
    static void shot(final Screen s) {
        SurfaceView from = source.get();
        if (from == null || !from.getHolder().getSurface().isValid()) { s.send("mirrorError", "Start the game first."); return; }
        Rect size = from.getHolder().getSurfaceFrame();
        final Bitmap b = Bitmap.createBitmap(LONG_SIDE, Math.max(2, LONG_SIDE * size.height() / Math.max(1, size.width())), Bitmap.Config.ARGB_8888);
        try {
            PixelCopy.request(from.getHolder().getSurface(), b, result -> {
                if (result != PixelCopy.SUCCESS) { RunLog.note("Still for the phone failed, code " + result); s.send("mirrorError", "The game's picture can't be copied right now. Try again while it's moving."); return; }
                new Thread(() -> {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    b.compress(Bitmap.CompressFormat.JPEG, 80, out);
                    final String still = "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
                    s.runOnUiThread(() -> { if (!s.isDestroyed()) s.send("mirrorShot", still); });
                }).start();
            }, new Handler(Looper.getMainLooper()));
        } catch (IllegalArgumentException | IllegalStateException e) { s.send("mirrorError", "The game's picture can't be copied right now."); }
    }
}
