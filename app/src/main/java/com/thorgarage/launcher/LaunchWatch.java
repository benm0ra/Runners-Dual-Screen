package com.thorgarage.launcher;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Decides whether a launch is working, from the log, the game's process and the pictures it draws. It only decides:
 * RunLog feeds it and acts. Times are milliseconds since the launch, without the time the game was paused.
 */
final class LaunchWatch {
    static final String RUNNING = "running", WORKS = "works", FAILED = "failed", STOPPED = "stopped", UNSURE = "unsure";
    /** One window's worth of messages is a few frames. This many can only be the game drawing. */
    static final int REAL = 30;
    private static final long GONE = 6000, CRASH = 8000, GRAPHICS = 15_000, SUSPECT = 25_000, STEADY = 20_000, MESSAGE = 60_000,
        QUIET = 90_000, MOST = 180_000, ACTIVE = 20_000;

    private static final Pattern THREAD = Pattern.compile("^([0-9a-f]{4,8}):"), CRASHED = Pattern.compile("^wine: Unhandled .*\\(thread ([0-9a-f]+)\\)");
    private static final Pattern NO_GRAPHICS = Pattern.compile("^err: +Dxvk(Instance|Adapter|Device)?\\b.*([Nn]ot supported|[Ff]ailed)|DXVK: No adapters found|^err: .*Failed to (create D3D11 device|initialize DXVK)");
    private static final Pattern NO_ENGINE = Pattern.compile("^CANNOT LINK EXECUTABLE|^wine: (could not (load|exec|open)|failed to (load|start|open))|^wine client error|^wineserver: ");
    private static final Pattern NOISE = Pattern.compile("winebth|readMonitorEdid|display metadata|OpenGL support is disabled|libGL|:fixme:");

    private final String exe;
    private final boolean trying;
    private final Set<String> gameThreads = new HashSet<String>(), otherThreads = new HashSet<String>();
    private final List<String> key = new ArrayList<String>();
    private String state = RUNNING, code = "", why = "";
    private long lastLine = -1, fatalAt = -1, grace, drawnAt = -1, realAt = -1, lastFrame = -1, counterAt = -1, frames;
    private long seenAt = -1, goneAt = -1, busyAt = -1, cpuAt = -1, cpu, quietUntil = QUIET, mostUntil = MOST, decidedAt;
    private boolean alive, fatalKnown;
    private String fatal = "";
    /** Only the person can tell whether it works, because the game shows something but gets stuck. */
    boolean judge;
    private int afterCrash, plain;

    /** exe is the game's file name, or "" when it isn't known. trying means the app is looking for settings by itself. */
    LaunchWatch(String exe, boolean trying) { this.exe = exe.toLowerCase(Locale.ROOT); this.trying = trying; }

    // ---- what happened

    synchronized void line(long now, String l) {
        lastLine = now;
        Matcher m = THREAD.matcher(l);
        if (m.find() && l.contains("Loaded L\"")) {
            String low = l.toLowerCase(Locale.ROOT);
            if (low.contains("\\unityplayer.dll\"") || !exe.isEmpty() && low.contains("\\" + exe + "\"")) gameThreads.add(m.group(1));
            else if (low.contains(".exe\"")) otherThreads.add(m.group(1));
            return;
        }
        Matcher c = CRASHED.matcher(l);
        if (c.find()) {
            keep(l);
            String t = c.group(1);
            if (otherThreads.contains(t) && !gameThreads.contains(t)) return; // one of Windows' own helpers
            fatalKnown = gameThreads.contains(t);
            // DXVK's complaint came first and says more than the crash that follows from it.
            fatal(now, fatal.equals("graphics") ? "graphics" : "crash", fatalKnown ? CRASH : SUSPECT);
            afterCrash = 5;
        } else if (NO_GRAPHICS.matcher(l).find()) { keep(l); fatalKnown = true; fatal(now, "graphics", GRAPHICS); }
        else if (NO_ENGINE.matcher(l).find()) { keep(l); fatalKnown = false; fatal(now, "engine", SUSPECT); }
        else if (afterCrash > 0 && l.trim().length() > 0 && !m.reset().find()) { afterCrash--; keep(l); }
        else if ((l.contains("err:") || l.startsWith("info:  DXVK:")) && plain < 10 && !NOISE.matcher(l).find()) { plain++; keep(l); }
    }

    /** A line of our own, which says nothing about the game being alive. */
    synchronized void note(String l) { keep(l); }

    private void keep(String l) {
        if (l.length() > 200) l = l.substring(0, 200);
        if (!key.contains(l) && key.size() < 24) key.add(l);
    }

    private void fatal(long now, String what, long wait) {
        if (fatalAt < 0 || wait < grace) { fatalAt = now; grace = wait; }
        fatal = what;
    }

    /** running is whether the game's own process exists, ticks the processor time all of Windows has used (100 a second). */
    synchronized void processes(long now, boolean running, long ticks) {
        if (running) { if (seenAt < 0) seenAt = now; alive = true; goneAt = -1; }
        else if (alive) { alive = false; goneAt = now; }
        // A fifth of one core or more counts as busy.
        if (cpuAt >= 0 && now > cpuAt && ticks - cpu >= (now - cpuAt) / 50) busyAt = now;
        cpu = ticks;
        cpuAt = now;
    }

    synchronized void drawn(long now) { if (drawnAt < 0) drawnAt = now; }

    /** Called often while pictures are being counted, also with 0. */
    synchronized void frames(long now, long count) {
        counterAt = now;
        if (count <= 0) return;
        frames += count;
        lastFrame = now;
        if (realAt < 0 && frames >= REAL) realAt = now;
    }

    /** All of Windows closed by itself. */
    synchronized void ended(long now, int status) {
        keep("Windows closed with code " + status);
        if (!state.equals(RUNNING)) return;
        if (!real()) fail(now, fatal.isEmpty() ? "gone" : fatal);
        else if (trying && now - since() < STEADY) fail(now, "closed");
        else decide(now, trying ? UNSURE : WORKS);
    }

    /** The engine gave up before Windows started. */
    synchronized void broke(long now, String reason) { keep(String.valueOf(reason)); if (state.equals(RUNNING)) fail(now, "engine"); }

    /** The person closed the game or the search. */
    synchronized void closing(long now) { if (state.equals(RUNNING)) decide(now, real() || drawnAt >= 0 ? UNSURE : STOPPED); }
    synchronized void stop(long now) { if (state.equals(RUNNING) || state.equals(FAILED)) decide(now, STOPPED); }

    /** There is something to judge: a picture that has been there for a while. */
    synchronized boolean ready(long now) { return judge && state.equals(RUNNING) && drew() && now - since() >= 2 * STEADY; }
    synchronized void answer(long now, boolean yes) {
        if (!state.equals(RUNNING)) return;
        if (yes) decide(now, WORKS); else fail(now, "stuck");
    }

    /** The person wants to keep waiting. */
    synchronized void again(long now) {
        if (!state.equals(FAILED)) return;
        state = RUNNING; code = why = "";
        fatalAt = -1; grace = 0; goneAt = -1;
        quietUntil = mostUntil = now + QUIET;
    }

    // ---- what it means

    /** A real picture: many frames, or any at all when nothing is counting them. */
    synchronized boolean real() { return realAt >= 0 || drawnAt >= 0 && counterAt < 0; }
    synchronized boolean counted() { return realAt >= 0; }
    private long since() { return realAt >= 0 ? realAt : drawnAt; }
    synchronized boolean drew() { return drawnAt >= 0 || realAt >= 0; }

    private boolean moving(long now) { return lastLine < 0 || now - lastLine < ACTIVE || busyAt >= 0 && now - busyAt < ACTIVE; }

    /** Returns "running" until it's clear, then the answer. */
    synchronized String check(long now) {
        if (!state.equals(RUNNING)) return state;
        // Both signs must agree, so a game that is hard to find among the processes but still working is left alone.
        boolean gone = goneAt >= 0 && now - goneAt >= GONE && !moving(now);
        if (real()) {
            // The game is on screen. From here, only one that is already dead counts as failed.
            boolean crashed = fatalKnown && fatal.equals("crash") && now - fatalAt >= GRAPHICS && lastFrame < fatalAt && realAt >= 0;
            if ((gone || crashed) && (trying || now - since() < STEADY)) fail(now, "closed");
            else if (!judge && now - since() >= STEADY && (trying ? realAt >= 0 && now - lastFrame < 5000 && lastFrame > goneAt : true)) decide(now, WORKS);
            return state;
        }
        boolean dead = gone || !alive && seenAt >= 0;
        if (gone) fail(now, fatal.isEmpty() ? "gone" : fatal);
        else if (fatalAt >= 0 && now - fatalAt >= grace && (fatalKnown || dead || !moving(now))) fail(now, fatal);
        // Unity shows its own error in a small window, which also counts as something drawn. Then nothing works on anything.
        else if (drawnAt >= 0) { if (now - counterAt < 5000 && now - drawnAt >= MESSAGE && !moving(now)) fail(now, "message"); }
        else if (now >= mostUntil) fail(now, "slow");
        else if (now >= quietUntil && !moving(now)) fail(now, "quiet");
        return state;
    }

    private void fail(long now, String c) {
        code = c;
        long s = now / 1000;
        why = c.equals("graphics") ? "The graphics driver or translator didn't work with these settings."
            : c.equals("crash") ? "The game crashed while starting."
            : c.equals("engine") ? "Windows itself didn't start."
            : c.equals("gone") ? "The game closed before it drew anything."
            : c.equals("closed") ? "The game drew a picture, then closed."
            : c.equals("stuck") ? "It showed something but didn't work."
            : c.equals("message") ? "The game only showed a small message window."
            : c.equals("quiet") ? "Nothing was drawn and nothing has happened for a while."
            : "Nothing was drawn after " + s + " seconds.";
        decide(now, FAILED);
    }

    private void decide(long now, String s) { state = s; decidedAt = now; }

    synchronized String state() { return state; }
    synchronized boolean settled() { return state.equals(WORKS); }
    synchronized String code() { return code; }
    synchronized String why() { return why; }

    /** For the page and for after the restart. */
    synchronized JSONObject json(String run, long now) throws JSONException {
        JSONObject o = new JSONObject().put("run", run).put("state", state).put("code", code).put("why", why).put("drawn", drew())
            .put("ready", ready(now)).put("secs", (state.equals(RUNNING) ? now : decidedAt) / 1000);
        return state.equals(RUNNING) ? o : o.put("log", new JSONArray(key));
    }

    // ---- which process is the game

    /** cmdline is /proc/pid/cmdline with its zero bytes. Others name the game too, as the program they should start. */
    static boolean isGame(String cmdline, String exe) {
        if (exe.isEmpty()) return false;
        for (String a : cmdline.split("\0")) {
            a = a.replace("\"", "").trim();
            String name = a.substring(Math.max(a.lastIndexOf('/'), a.lastIndexOf('\\')) + 1);
            if (name.isEmpty() || name.matches("wine(64)?(-preloader)?|linker64")) continue;
            return name.equalsIgnoreCase(exe);
        }
        return false;
    }

    /** The search for the report: each try, how it went, and the lines that say why. */
    static String history(JSONObject find) {
        JSONArray tries = find == null ? null : find.optJSONArray("tries");
        if (tries == null || tries.length() == 0) return "";
        StringBuilder b = new StringBuilder("\n\n--- Search for settings that work\nBuild: ").append(find.optString("kind"))
            .append(find.optBoolean("got") ? ". Found some\n" : find.optBoolean("on") ? ". Still going\n" : ". Nothing found yet\n");
        for (int i = 0; i < tries.length(); i++) {
            JSONObject t = tries.optJSONObject(i);
            if (t == null) continue;
            b.append("Try ").append(i + 1).append(": ").append(t.optString("text")).append(". ").append(t.optString("res", "no result"))
                .append(" after ").append(t.optInt("secs")).append(" s. ").append(t.optString("why")).append("\n  ").append(t.optJSONObject("set")).append('\n');
            JSONArray log = t.optJSONArray("log");
            for (int j = 0; log != null && j < log.length(); j++) b.append("  | ").append(log.optString(j)).append('\n');
        }
        return b.toString();
    }
}
