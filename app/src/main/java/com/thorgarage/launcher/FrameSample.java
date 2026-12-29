package com.thorgarage.launcher;

/** One opt-in sample of game-window updates. Never counts display refreshes as frames. */
public final class FrameSample {
    public interface Result { void save(int frames, long millis, int late); }
    private static volatile FrameSample active;
    private final Result result;
    private final int target;
    private long first, start, last;
    private int frames, late;
    private boolean batched;

    FrameSample(int target, Result result) {
        this.target = target;
        this.result = result;
    }

    static void arm(int target, Result result) {
        active = result == null ? null : new FrameSample(target, result);
    }

    public static void tick(long count, boolean batch) {
        FrameSample sample = active;
        if (sample != null) sample.record(System.nanoTime() / 1_000_000L, count, batch);
    }

    synchronized void record(long now, long count, boolean batch) {
        if (count <= 0 || count > 10000) return;
        if (frames < 0 || now <= last) return;
        long delta = now - last;
        last = now;
        if (first == 0 || delta > 3000 || batched != batch) {
            batched = batch;
            first = now;
            start = frames = late = 0;
        }
        if (now - first < 30000) return;
        if (start == 0) { start = now; return; }
        frames += (int) count;
        if (delta * target > 1500) late++;
        if (now - start >= 60000) {
            int total = frames;
            frames = -1;
            if (active == this) active = null;
            result.save(total, now - start, batched ? -1 : late);
        }
    }
}
