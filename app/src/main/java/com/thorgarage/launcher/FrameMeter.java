package com.thorgarage.launcher;

import java.util.Arrays;
import java.util.Locale;

/** Measures one minute of driving for Auto Tune: the average, how low it dips, and how busy the graphics chip was. */
public final class FrameMeter {
    interface Done { void save(String json); }
    private static final int SECONDS = 60, SETTLE = 5000, WITHOUT_PHONE = 90_000, PAUSE = 3000;
    private static volatile FrameMeter active;

    private final String id;
    private final boolean byHand;
    private final Done done;
    private final int[] perSecond = new int[SECONDS];
    private long first, begin = -1, lastFrame;
    private long gpuSum;
    private int gpuCount;
    private String result;

    FrameMeter(String id, boolean byHand, Done done) { this.id = id; this.byHand = byHand; this.done = done; }

    /** byHand waits for Start on the phone. Without a phone it starts by itself after a minute and a half. */
    static void arm(String id, boolean byHand, Done done) { active = id.isEmpty() ? null : new FrameMeter(id, byHand, done); }
    static void start() { FrameMeter m = active; if (m != null) m.start(now()); }
    static String status() { FrameMeter m = active; return m == null ? "" : m.status(now()); }
    private static long now() { return System.nanoTime() / 1_000_000L; }

    /** The game's own window, never the display's refresh rate. gpu is 0 to 100, or -1 when Android hides it. */
    public static void tick(long frames, int gpu) { FrameMeter m = active; if (m != null) m.record(now(), frames, gpu); }

    synchronized void start(long now) {
        if (result != null || first == 0) return;
        begin = now + SETTLE;
        lastFrame = now;
        clear();
    }

    private void clear() { Arrays.fill(perSecond, 0); gpuSum = gpuCount = 0; }

    synchronized void record(long now, long frames, int gpu) {
        if (result != null || frames < 0 || frames > 10_000) return;
        if (frames > 0) {
            if (first == 0) first = lastFrame = now;
            // A loading screen or pause would drag the numbers down, so measure again from here.
            if (begin >= 0 && now - lastFrame > PAUSE) { begin = now + SETTLE; clear(); }
            lastFrame = now;
        }
        if (begin < 0) { if (!byHand && first != 0 && now - first > WITHOUT_PHONE) start(now); return; }
        if (now < begin) return;
        int second = (int) ((now - begin) / 1000);
        if (second < SECONDS) {
            perSecond[second] += (int) frames;
            if (gpu >= 0 && gpu <= 100) { gpuSum += gpu; gpuCount++; }
            return;
        }
        if (now - lastFrame > PAUSE) return; // stopped on a loading screen right at the end, so the next frame restarts it
        int total = 0;
        for (int n : perSecond) total += n;
        int[] sorted = perSecond.clone();
        Arrays.sort(sorted);
        result = String.format(Locale.ROOT, "{\"id\":\"%s\",\"state\":\"done\",\"fps\":%.1f,\"low\":%d,\"gpu\":%d}",
            id, total / (double) SECONDS, sorted[SECONDS / 10 - 1], gpuCount == 0 ? -1 : Math.round((float) gpuSum / gpuCount));
        done.save(result);
    }

    synchronized String status(long now) {
        if (result != null) return result;
        int left = begin < 0 ? SECONDS : (int) Math.min(SECONDS, Math.max(0, SECONDS - (now - begin) / 1000));
        int second = begin < 0 ? 0 : (int) ((now - begin) / 1000);
        int fps = second > 0 && second <= SECONDS && now >= begin ? perSecond[second - 1] : 0;
        return String.format(Locale.ROOT, "{\"id\":\"%s\",\"state\":\"%s\",\"left\":%d,\"now\":%d}",
            id, first == 0 ? "loading" : begin < 0 ? "ready" : now < begin ? "settling" : "measuring", left, fps);
    }
}
