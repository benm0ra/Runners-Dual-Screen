package com.thorgarage.launcher;

public class MeterTest {
    static int n;
    static void ok(boolean c, String m) { if (!c) throw new AssertionError(m); n++; }
    public static void main(String[] a) {
        String[] got = {null};
        FrameMeter m = new FrameMeter("t1", true, j -> got[0] = j);
        ok(m.status(1).contains("loading"), "waits for the game to draw");
        m.start(50); ok(m.status(60).contains("loading"), "Start does nothing before the first frame");
        long t = 100;
        for (; t < 200_000; t += 100) m.record(t, 6, 50);
        ok(got[0] == null && m.status(t).contains("ready"), "never starts by itself while the phone is there");
        m.start(t); ok(m.status(t).contains("settling"), "settles first");
        long from = t;
        for (; t < from + 30_000; t += 100) m.record(t, 3, 90);
        ok(m.status(t).contains("\"now\":30"), "shows the live rate " + m.status(t));
        t += 8000; m.record(t, 3, 90); ok(m.status(t).contains("settling"), "a loading screen restarts the minute");
        from = t + 100;
        for (t = from; t < from + 70_000; t += 100) m.record(t, (t - from) % 20_000 < 2000 ? 1 : 4, 90); // 40 FPS with dips to 10
        ok(got[0] != null, "finishes");
        ok(got[0].matches(".*\"low\":1\\d,.*") && got[0].contains("\"gpu\":90") && got[0].matches(".*\"fps\":3[67]\\.\\d.*"), "average, dips and graphics load " + got[0]);
        String first = got[0]; got[0] = null; m.start(t); for (long e = t + 90_000; t < e; t += 100) m.record(t, 9, 10);
        ok(got[0] == null && m.status(t).equals(first), "saves once and keeps the result");
        FrameMeter alone = new FrameMeter("t2", false, j -> got[0] = j);
        for (t = 100; t < 170_000; t += 100) alone.record(t, 3, -1);
        ok(got[0] != null && got[0].contains("\"fps\":30.0") && got[0].contains("\"gpu\":-1"), "without a phone it starts by itself " + got[0]);
        System.out.println(n + " meter checks passed");
    }
}
