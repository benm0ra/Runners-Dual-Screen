package com.thorgarage.launcher;

public class FrameTest {
    public static void main(String[] args) {
        int[] calls = {0};
        FrameSample s = new FrameSample(30, (frames, ms, late) -> {
            if (frames != 1500 || ms != 60000 || late != 0) throw new AssertionError();
            calls[0]++;
        });
        for (int t = 1; t < 60000; t += 40) s.record(t, 1, false);
        for (int t = 100001; t < 190001; t += 40) s.record(t, 1, false);
        if (calls[0] != 0) throw new AssertionError("pause must restart warmup");
        s.record(190001, 1, false);
        s.record(190041, 1, false);
        if (calls[0] != 1) throw new AssertionError("expected exactly one sample");
        FrameSample nativeHud = new FrameSample(30, (frames, ms, late) -> {
            if (frames != 1800 || ms != 60000 || late != -1) throw new AssertionError();
            calls[0]++;
        });
        for (int t = 1; t <= 90001; t += 100) nativeHud.record(t, 3, true);
        if (calls[0] != 2) throw new AssertionError("missing native sample");
        System.out.println("Frame sampling passed");
    }
}
