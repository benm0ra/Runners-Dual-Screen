package com.thorgarage.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Keeps what Windows, DXVK and the game said during the last run, so a launch that fails can be explained. */
public final class RunLog implements com.winlator.cmod.core.Callback<String> {
    private static final long LIMIT = 700_000;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static RunLog current;
    private static Runnable quit;

    private final long began = System.currentTimeMillis();
    private FileWriter out;
    private long written;
    private boolean drawn, over;

    static File dir() { return new File(Environment.getExternalStorageDirectory(), "RunnersDualScreen/logs"); }
    private static File first() { return new File(dir(), "last-run.txt"); }
    private static File rest() { return new File(dir(), "last-run-end.txt"); }

    /** Starts a new log and, if the game still hasn't drawn after 90 seconds, offers a way out. */
    public static RunLog start(final Activity game, final Runnable quit) {
        final RunLog log = new RunLog();
        current = log;
        RunLog.quit = quit;
        try {
            dir().mkdirs();
            rest().delete();
            log.out = new FileWriter(first(), false);
        } catch (IOException e) { log.out = null; } // logging must never stop a launch
        UI.postDelayed(new Runnable() { public void run() {
            if (current != log || log.drawn || log.over || game.isFinishing() || game.isDestroyed()) return;
            final Runnable again = this;
            new Thread(new Runnable() { public void run() { processes(); } }).start();
            new AlertDialog.Builder(game).setTitle("The game hasn't drawn anything yet")
                .setMessage("It has been " + log.seconds() + " seconds. The first launch can take a few minutes, so waiting is fine.\n\nIf you stop, open Setup, Help, Copy report. It now says what went wrong.")
                .setPositiveButton("Keep waiting", null).setNegativeButton("Stop", (d, w) -> quit.run())
                .setOnDismissListener(d -> UI.postDelayed(again, 90_000)).show();
        } }, 90_000);
        return log;
    }

    /** Closes the running game the same way as its own Exit button. */
    static void quit() { if (quit != null) UI.post(quit); }

    private long seconds() { return (System.currentTimeMillis() - began) / 1000; }

    /** The game's first picture reached the screen. */
    public static void drawn() {
        RunLog log = current;
        if (log == null || log.drawn) return;
        log.drawn = true;
        note("The game drew its first picture");
    }

    public static void ended(int code) {
        RunLog log = current;
        if (log == null) return;
        note("Windows closed with code " + code);
        log.over = true;
    }

    public static void note(String what) {
        RunLog log = current;
        if (log != null) log.write("[" + log.seconds() + "s] " + what);
    }

    @Override public void call(String line) {
        if (line != null && !line.startsWith("_r_debug")) write(line.length() > 600 ? line.substring(0, 600) : line);
    }

    private synchronized void write(String line) {
        if (out == null) return;
        try {
            // The start is kept as it is. After that, only the newest part is kept.
            if (written > LIMIT) { out.close(); out = new FileWriter(rest(), false); written = 0; }
            out.write(line + "\n");
            out.flush();
            written += line.length() + 1;
        } catch (IOException e) { out = null; }
    }

    /** T after a process name means it is paused, Z means it already died. */
    private static void processes() {
        StringBuilder b = new StringBuilder("Still running:");
        for (String pid : com.winlator.cmod.core.ProcessHelper.listRunningWineProcesses()) {
            try {
                String stat = line(new File("/proc/" + pid + "/stat"));
                String name = stat.substring(stat.indexOf('(') + 1, stat.lastIndexOf(')'));
                b.append(' ').append(name).append(':').append(stat.charAt(stat.lastIndexOf(')') + 2));
            } catch (Exception ignored) {} // it closed while we looked
        }
        note(b.toString());
    }

    private static String line(File f) throws IOException {
        BufferedReader r = new BufferedReader(new FileReader(f));
        try { return String.valueOf(r.readLine()); } finally { r.close(); }
    }

    /** The parts of the last run worth reading: how it began, every complaint, and how it ended. */
    static String summary(File prefix, File gameDir) {
        StringBuilder b = new StringBuilder("\n\n--- Game folder\n");
        File[] files = gameDir == null ? null : gameDir.listFiles();
        if (files == null) b.append("Can't be read\n");
        else for (int i = 0; i < files.length && i < 40; i++) b.append(files[i].getName()).append(files[i].isDirectory() ? "/" : " " + files[i].length()).append('\n');
        b.append("\n--- Last run").append(first().isFile() ? "\n" + pick(first(), 90, 170) : ": no log yet. Launch the game once, then copy the report again.\n");
        if (rest().isFile()) b.append("\n--- Last run, end\n").append(pick(rest(), 0, 120));
        File player = newest(prefix, 0, null);
        b.append("\n--- Game's own log\n").append(player == null ? "None, so the game stopped before Unity started\n"
            : (player.lastModified() < first().lastModified() - 3_600_000L ? "(from an older run)\n" : "") + pick(player, 60, 80));
        return b.length() > 60_000 ? b.substring(0, 60_000) : b.toString();
    }

    private static String pick(File f, int head, int tail) {
        List<String> start = new ArrayList<String>();
        ArrayDeque<String> end = new ArrayDeque<String>();
        int skipped = 0;
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            for (String l; (l = r.readLine()) != null; ) {
                if (l.trim().isEmpty()) continue;
                if (l.length() > 260) l = l.substring(0, 260);
                if (start.size() < head) { start.add(l); continue; }
                end.add(l);
                if (end.size() > tail) { end.poll(); skipped++; }
            }
        } catch (IOException e) { return "Can't be read: " + e.getMessage() + "\n"; }
        StringBuilder b = new StringBuilder();
        for (String l : start) b.append(l).append('\n');
        if (skipped > 0) b.append("... ").append(skipped).append(" lines left out\n");
        for (String l : end) b.append(l).append('\n');
        return b.toString();
    }

    /** Unity writes Player.log under AppData/LocalLow/company/game. */
    private static File newest(File d, int depth, File best) {
        File[] in = depth > 9 ? null : d.listFiles();
        if (in == null) return best;
        for (File f : in) {
            if (f.isFile() && f.getName().equals("Player.log") && (best == null || f.lastModified() > best.lastModified())) best = f;
            else if (f.isDirectory() && (depth != 1 || f.getName().equals("users")) && !f.getName().equals("dosdevices")) best = newest(f, depth + 1, best);
        }
        return best;
    }
}
