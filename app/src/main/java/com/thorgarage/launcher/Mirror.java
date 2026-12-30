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
 * Shows a part of the game's picture, like its cluster or map, on the phone. It copies finished frames from the game's own
 * surface, so the game doesn't know. Nothing runs while it's hidden, and it copies a small picture 15 times a second,
 * because every copy takes a little time from the graphics chip.
 */
public final class Mirror {
    private static final long EVERY = 66;
    private static final int LONG_SIDE = 640;
    private static WeakReference<SurfaceView> source = new WeakReference<>(null);

    private final Activity on;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private HandlerThread thread;
    private Handler work;
    private volatile SurfaceView view;
    private volatile int round;
    private RectF area;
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

    /** Where on the phone, in pixels, and which part of the game, from 0 to 1. On the UI thread. */
    void show(Rect at, RectF part) {
        String now = at + " " + part;
        if (now.equals(shown)) return;
        hide();
        if (at.width() < 20 || at.height() < 20) return;
        shown = now;
        area = part;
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
        work.post(() -> next(mine));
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

    private void next(final int mine) {
        if (mine != round) return;
        final SurfaceView from = source.get(), to = view;
        final Surface s = from == null ? null : from.getHolder().getSurface();
        if (s == null || !s.isValid() || to == null || !to.getHolder().getSurface().isValid()) { work.postDelayed(() -> next(mine), 300); return; }
        final long began = android.os.SystemClock.elapsedRealtime();
        try {
            Rect size = from.getHolder().getSurfaceFrame(), part = part(area, size.width(), size.height());
            float k = Math.min(1f, LONG_SIDE / (float) Math.max(part.width(), part.height()));
            int w = Math.max(2, Math.round(part.width() * k)), h = Math.max(2, Math.round(part.height() * k));
            if (picture == null || picture.getWidth() != w || picture.getHeight() != h) picture = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            PixelCopy.request(s, part, picture, result -> {
                if (mine != round) return;
                long took = android.os.SystemClock.elapsedRealtime() - began;
                if (result == PixelCopy.SUCCESS) { fails = 0; spent += took; if (++copies == 1) RunLog.note("Picture on the phone works: " + part.width() + "x" + part.height() + ", first copy " + took + " ms"); draw(to); }
                else if (++fails == 30) failed(mine, result);
                work.postDelayed(() -> next(mine), Math.max(10, (fails > 0 ? 300 : EVERY) - took));
            }, work);
        } catch (IllegalArgumentException | IllegalStateException e) { // the surface went away in between
            if (++fails == 30) failed(mine, -1);
            work.postDelayed(() -> next(mine), 300);
        }
    }

    private void failed(int mine, int code) {
        RunLog.note("Picture on the phone doesn't work, code " + code);
        ui.post(() -> { if (mine == round) { hide(); ((Screen) on).send("mirrorError", "The game's picture can't be copied here. It may work with a different graphics driver."); } });
    }

    private void draw(SurfaceView to) {
        picture.setPixel(0, 0, picture.getPixel(0, 0)); // tells Android that the pixels changed
        Canvas c = null;
        try {
            c = to.getHolder().getSurface().lockHardwareCanvas();
            float k = Math.min(c.getWidth() / (float) picture.getWidth(), c.getHeight() / (float) picture.getHeight());
            float w = picture.getWidth() * k, h = picture.getHeight() * k, l = (c.getWidth() - w) / 2, t = (c.getHeight() - h) / 2;
            c.drawColor(Color.BLACK);
            c.drawBitmap(picture, null, new RectF(l, t, l + w, t + h), new Paint(Paint.FILTER_BITMAP_FLAG));
        } catch (IllegalArgumentException | IllegalStateException ignored) { // the phone page closed
        } finally { if (c != null) try { to.getHolder().getSurface().unlockCanvasAndPost(c); } catch (RuntimeException ignored) {} }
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
