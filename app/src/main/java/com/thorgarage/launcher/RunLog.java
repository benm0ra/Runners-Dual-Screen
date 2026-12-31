package com.thorgarage.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONException;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Keeps what Windows, DXVK and the game said during the last run, and speaks up when a launch fails. */
public final class RunLog implements com.winlator.cmod.core.Callback<String> {
    private static final long LIMIT = 700_000;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static RunLog current;
    private static Runnable quit;

    private final long began = System.currentTimeMillis();
    private FileWriter out;
    private long written;
    private boolean drawn, over;
    private final LaunchWatch watch;
    private final Activity game;
    private final String run, exe;
    private final boolean trying, ask;
    private volatile long pausedAt, paused;
    private AlertDialog dialog;
    private long askAgain;
    private static com.winlator.cmod.core.Callback<String> loading;
    private static Runnable picture;

    private RunLog(Activity game) {
        Intent i = game.getIntent();
        this.game = game;
        run = i.getStringExtra("runId") == null ? "" : i.getStringExtra("runId"); // empty when started from the engine's own screens
        exe = i.getStringExtra("runExe") == null ? "" : i.getStringExtra("runExe");
        trying = i.getStringExtra("runTry") != null;
        ask = i.getBooleanExtra("runAsk", false);
        watch = new LaunchWatch(exe, trying);
        watch.judge = trying && i.getBooleanExtra("runJudge", false);
    }

    static File dir() { return new File(Environment.getExternalStorageDirectory(), "RunnersDualScreen/logs"); }
    private static File first() { return new File(dir(), "last-run.txt"); }
    private static File rest() { return new File(dir(), "last-run-end.txt"); }

    /** Starts a new log and watches the launch. If it fails, offers a way out, or moves on when the app is trying settings. */
    public static RunLog start(final Activity game, final Runnable quit) {
        final RunLog log = new RunLog(game);
        current = log;
        RunLog.quit = quit;
        try {
            dir().mkdirs();
            first().renameTo(before()); // so a crash can still be looked at after one more launch
            rest().delete();
            for (String n : new String[] {"game", "game-crash"}) new File(dir(), n + ".txt").renameTo(new File(dir(), n + "-before.txt"));
            log.out = new FileWriter(first(), false);
        } catch (IOException e) { log.out = null; } // logging must never stop a launch
        Thread t = new Thread(new Runnable() { public void run() { log.follow(); } }, "RunWatch");
        t.setDaemon(true);
        t.start();
        return log;
    }

    private void follow() {
        while (current == this && !over && !watch.state().equals(LaunchWatch.WORKS)) {
            try { Thread.sleep(2000); } catch (InterruptedException e) { return; }
            if (pausedAt > 0) continue; // the clock and the game both stand still
            scan();
            if (pausedAt > 0) continue;
            String was = watch.state(), now = watch.check(time());
            if (watch.ready(time()) && time() > askAgain) { askAgain = time() + 120_000; UI.post(new Runnable() { public void run() { judge(); } }); }
            if (now.equals(was)) {
                if (dialog != null && was.equals(LaunchWatch.FAILED) && watch.real()) UI.post(new Runnable() { public void run() { hideDialog(); } });
                continue;
            }
            if (now.equals(LaunchWatch.FAILED)) processes();
            decided();
        }
    }

    /** Call after the watch made up its mind. */
    private void decided() {
        String s = watch.state();
        note("Launch " + s + (watch.why().isEmpty() ? "" : ": " + watch.why()));
        store(false);
        if (s.equals(LaunchWatch.WORKS) && trying) { UI.post(new Runnable() { public void run() {
            android.widget.Toast.makeText(game, "These settings work. They're saved.", android.widget.Toast.LENGTH_LONG).show();
            Screen.outcome();
        } }); }
        if (!s.equals(LaunchWatch.FAILED) || over) return;
        UI.post(new Runnable() { public void run() {
            if (current != RunLog.this || game.isFinishing() || game.isDestroyed()) return;
            if (trying) { say("That didn't work. Closing it to try the next settings"); quit.run(); }
            else offer();
        } });
    }

    private void offer() {
        String code = watch.code();
        boolean waiting = code.equals("quiet") || code.equals("slow");
        AlertDialog.Builder b = new AlertDialog.Builder(game).setTitle(waiting ? "The game hasn't drawn anything yet" : "The game didn't start")
            .setMessage(watch.why() + (waiting ? " The very first launch can take a few minutes, so waiting is fine." : "")
                + (ask ? "\n\nThe app can look for settings that work. It starts the game again with different ones, up to 8 times, and stops at the first that runs. Your own settings are kept." : "\n\nIf you stop, open Setup, Help, Copy report. It says what went wrong."))
            .setNegativeButton("Stop", (d, w) -> quit())
            .setOnCancelListener(d -> keepWaiting());
        if (ask) b.setPositiveButton("Find settings that work", (d, w) -> { store(true); quit(); }).setNeutralButton("Keep waiting", (d, w) -> keepWaiting());
        else b.setPositiveButton("Keep waiting", (d, w) -> keepWaiting());
        dialog = b.show();
        android.view.View main = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (main != null) main.requestFocus(); // so A picks it on a controller
    }

    /** Asks on the game screen. Without an answer the question goes away after half a minute, the game stays open, and it comes back later. */
    private void judge() {
        if (current != this || over || !watch.ready(time()) || game.isFinishing() || game.isDestroyed() || dialog != null) return;
        final AlertDialog d = new AlertDialog.Builder(game).setTitle("Is it working?")
            .setMessage("If the picture is stuck or black, the app tries the next settings. You can also answer on the other screen.")
            .setPositiveButton("Yes, keep these settings", (x, w) -> answer(true))
            .setNegativeButton("No, try the next", (x, w) -> answer(false))
            .setNeutralButton("Give it longer", null)
            .setOnDismissListener(x -> dialog = null).create();
        dialog = d;
        d.show();
        d.getButton(AlertDialog.BUTTON_NEUTRAL).requestFocus(); // a stray press changes nothing
        UI.postDelayed(new Runnable() { public void run() { try { d.dismiss(); } catch (Exception ignored) {} } }, 30_000);
    }

    /** From either screen. */
    static void answer(final boolean yes) {
        UI.post(new Runnable() { public void run() {
            RunLog log = current;
            if (log == null || log.over || !log.watch.state().equals(LaunchWatch.RUNNING)) return;
            if (log.dialog != null) log.dialog.dismiss();
            log.watch.answer(log.time(), yes);
            new Thread(new Runnable() { public void run() { log.decided(); } }).start();
        } });
    }

    private void keepWaiting() { dialog = null; watch.again(time()); store(false); }
    private void hideDialog() { if (dialog == null) return; try { dialog.dismiss(); } catch (Exception ignored) {} keepWaiting(); }

    /** Milliseconds since the launch, without the time the game was paused. */
    private long time() { long p = pausedAt; return (p > 0 ? p : System.currentTimeMillis()) - began - paused; }

    /** Saved at once, because quitting the game ends this process. find means the person asked to look for settings. */
    private void store(boolean find) {
        if (run.isEmpty()) return;
        try { game.getSharedPreferences("garage", Activity.MODE_PRIVATE).edit().putString("outcome", watch.json(run, time()).put("find", find).put("crashed", dead).put("clean", clean && !dead && crashLine == 0).toString()).commit(); }
        catch (JSONException ignored) {}
    }

    /** How the running launch is going, or "" when none is. */
    static String outcome() {
        RunLog log = current;
        if (log == null || log.over || log.run.isEmpty()) return "";
        try { return log.watch.json(log.run, log.time()).put("live", true).toString(); } catch (JSONException e) { return ""; }
    }

    // ---- what the game screen reports

    /** The game screen went to the back or came to the front. In the back, all of Windows is stopped. */
    public static void paused(boolean on) {
        RunLog log = current;
        if (log == null) return;
        long now = System.currentTimeMillis(), since = log.pausedAt;
        if (on && since == 0) log.pausedAt = now;
        else if (!on && since > 0) { log.paused += now - since; log.pausedAt = 0; }
    }

    /** Where to show what's happening on the loading screen. */
    public static void loading(com.winlator.cmod.core.Callback<String> screen) { loading = screen; }
    /** What takes the loading screen away. */
    public static void picture(Runnable close) { picture = close; }
    private static void say(String text) { if (loading != null) loading.call(text); }

    /** Pictures of the game's window, counted while the FPS counter is on. */
    public static void frames(long count) {
        RunLog log = current;
        if (log == null) return;
        log.watch.frames(log.time(), count);
        log.speed(count);
        // The engine may not recognise the game's window, but counted pictures are proof. Nothing may cover them then.
        if (!log.drawn && log.watch.counted()) { drawn(); if (picture != null) picture.run(); }
    }

    private long minuteAt, secondAt;
    private int minute, second, lowest;
    private float seconds;
    /** One line a minute with the real speed, so a report shows it. Seconds without any picture are loading screens and don't count. */
    private void speed(long count) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (minuteAt == 0) { minuteAt = secondAt = now; lowest = Integer.MAX_VALUE; }
        second += count;
        if (now - secondAt >= 1000) {
            float took = (now - secondAt) / 1000f;
            if (second > 0 && took < 1.5f) { minute += second; seconds += took; lowest = Math.min(lowest, Math.round(second / took)); }
            secondAt = now; second = 0;
        }
        if (now - minuteAt < 60_000) return;
        if (seconds > 10) note("Speed: " + Math.round(minute / seconds) + " FPS on average, " + lowest + " at worst");
        minuteAt = now; minute = 0; seconds = 0; lowest = Integer.MAX_VALUE;
    }

    /** The person stops the search from either screen. */
    public static void stopSearch() {
        RunLog log = current;
        if (log == null) return;
        if (!log.watch.state().equals(LaunchWatch.WORKS)) { log.watch.stop(log.time()); log.store(false); }
        UI.post(new Runnable() { public void run() { say("Stopping"); } });
        quit();
    }

    /** The game screen is closing, whoever asked for it. */
    public static void closing() {
        RunLog log = current;
        if (log == null || log.over) return;
        log.flush();
        log.keepGameLog();
        String was = log.watch.state();
        log.watch.closing(log.time());
        log.clean = true;
        if (!was.equals(log.watch.state()) || was.equals(LaunchWatch.WORKS)) log.store(false);
    }

    /** The engine couldn't get as far as starting Windows. */
    public static void broke(String why) {
        RunLog log = current;
        if (log == null) return;
        note("Couldn't start: " + why);
        log.watch.broke(log.time(), why);
        log.over = true;
        log.store(false);
    }

    /** A try that never drew anything can't have progress to back up, and eight of them would push out the good backups. */
    public static boolean worthBackup() { RunLog log = current; return log == null || !log.trying || log.watch.drew(); }

    /** Closes the running game the same way as its own Exit button. */
    static void quit() { if (quit != null) UI.post(quit); }

    /** Next to the run log, so a computer can read it too. The game keeps its own where only this app can look. */
    private void keepGameLog() {
        if (prefix == null || kept) return;
        kept = true;
        final File dir = prefix;
        Thread t = new Thread(new Runnable() { public void run() {
            for (String[] f : new String[][] {{"Player.log", "game.txt"}, {"error.log", "game-crash.txt"}}) try {
                File from = newest(dir, f[0]);
                if (from != null && from.lastModified() >= began && from.length() < 20_000_000) java.nio.file.Files.copy(from.toPath(), new File(dir(), f[1]).toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException | RuntimeException ignored) {} // the report still finds them
            keepGameSettings(new File(dir, "user.reg"), new File(dir(), "game-settings.txt"));
        } }, "GameLog");
        t.start();
    }
    /** The game's options, such as its graphics quality. Only numbers, so nothing personal like a name goes along. */
    private static void keepGameSettings(File reg, File to) {
        try (BufferedReader r = new BufferedReader(new FileReader(reg)); FileWriter w = new FileWriter(to, false)) {
            boolean in = false;
            for (String l; (l = r.readLine()) != null; ) {
                if (l.startsWith("[")) in = l.toUpperCase(java.util.Locale.ROOT).contains("PLANET JEM");
                else if (in && (l.contains("\"=dword:") || l.contains("\"=hex(4):"))) w.write(l + "\n");
            }
        } catch (IOException ignored) {}
    }
    private boolean kept;
    private File prefix;
    /** Where this run's Windows lives, and what it was started with. */
    public static void with(File prefix, String tune) {
        RunLog log = current;
        if (log == null) return;
        log.prefix = prefix;
        note("Tune: " + tune);
    }

    private long seconds() { return (System.currentTimeMillis() - began) / 1000; }

    /** The game's first picture reached the screen. */
    public static void drawn() {
        RunLog log = current;
        if (log == null || log.drawn) return;
        log.drawn = true;
        log.watch.drawn(log.time());
        note("The game drew its first picture");
        if (log.watch.state().equals(LaunchWatch.RUNNING)) log.store(false);
    }

    public static void ended(int code) {
        RunLog log = current;
        if (log == null) return;
        note("Windows closed with code " + code);
        log.keepGameLog();
        String was = log.watch.state();
        log.watch.ended(log.time(), code);
        log.over = true;
        log.clean = true;
        if (!was.equals(log.watch.state())) log.decided(); else if (was.equals(LaunchWatch.WORKS)) log.store(false);
    }

    public static void note(String what) {
        RunLog log = current;
        if (log == null) return;
        String line = "[" + log.seconds() + "s] " + what;
        log.watch.note(line);
        log.write(line);
        log.flush(); // these are few, and often the last words before this process ends
    }

    @Override public void call(String line) {
        if (line == null || line.startsWith("_r_debug")) return;
        if (line.length() > 600) line = line.substring(0, 600);
        write(line);
        crashes(line);
        if (!watch.settled()) watch.line(time(), line); // once the game runs, nobody needs its lines weighed
    }

    /**
     * The game itself crashed when its crash handler starts right after a crash line. That was so in every crash recorded on a
     * real Thor, and a helper program that crashes doesn't do it. The game then hangs behind Unity's crash window, so this
     * writes everything down, closes it and goes back to the launcher.
     */
    private void crashes(String line) {
        if (line.startsWith("wine: Unhandled ") || line.startsWith("wine: Unimplemented function ")) { crashLine = System.currentTimeMillis(); note("Something crashed. The line above says what"); return; }
        if (dead || crashLine == 0 || !line.contains("UnityCrashHandler") || System.currentTimeMillis() - crashLine > 60_000) return;
        dead = true;
        note("It was the game");
        if (!watch.state().equals(LaunchWatch.WORKS)) return; // during a launch, the watch decides
        store(false);
        UI.postDelayed(new Runnable() { public void run() { if (current == RunLog.this && !over) { note("Closing the crashed game"); quit(); } } }, 8000);
    }
    private long crashLine;
    private volatile boolean dead, clean;

    private synchronized void write(String line) {
        if (out == null) return;
        try {
            // The start is kept as it is. After that, only the newest part is kept.
            if (written > LIMIT) { out.close(); out = new FileWriter(rest(), false); written = 0; }
            out.write(line + "\n");
            written += line.length() + 1;
            // Storage is slow, and a noisy game can write hundreds of lines a second, so save them together.
            if (!saving) { saving = true; UI.postDelayed(new Runnable() { public void run() { flush(); } }, 500); }
        } catch (IOException e) { out = null; }
    }
    private boolean saving;

    private synchronized void flush() {
        saving = false;
        try { if (out != null) out.flush(); } catch (IOException e) { out = null; }
    }

    /** Looks for the game's own process and how much processor time all of Windows has used. */
    private void scan() {
        boolean alive = false;
        long ticks = 0;
        for (String pid : com.winlator.cmod.core.ProcessHelper.listRunningWineProcesses()) {
            try {
                String stat = line(new File("/proc/" + pid + "/stat"));
                String[] f = stat.substring(stat.lastIndexOf(')') + 2).split(" ");
                ticks += Long.parseLong(f[11]) + Long.parseLong(f[12]);
                if (!f[0].equals("Z") && LaunchWatch.isGame(line(new File("/proc/" + pid + "/cmdline")), exe)) alive = true;
            } catch (Exception ignored) {} // it closed while we looked
        }
        watch.processes(time(), alive, ticks);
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
        File crash = newest(prefix, "error.log");
        if (crash != null) b.append("\n--- Unity's crash report, ").append(new java.util.Date(crash.lastModified())).append('\n').append(pick(crash, 70, 0));
        if (before().isFile()) b.append("\n--- The run before, end\n").append(pick(before(), 0, 40));
        File player = newest(prefix, "Player.log");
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

    private static File before() { return new File(dir(), "run-before.txt"); }

    /** Unity writes error.log under Temp when it crashes, and Player.log under AppData/LocalLow/company/game. */
    static File newest(File prefix, String name) {
        File best = null;
        File[] users = new File(prefix, "drive_c/users").listFiles();
        if (users != null) for (File u : users) if (!java.nio.file.Files.isSymbolicLink(u.toPath()))
            for (String in : new String[] {"AppData/LocalLow", "AppData/Local/Temp", "Temp"}) best = newest(new File(u, in), 0, best, name);
        return best;
    }

    /** Never through a link: Windows' folders have some that lead out into all of the Thor's storage, and searching that takes minutes. */
    private static File newest(File d, int depth, File best, String name) {
        File[] in = depth > 5 || java.nio.file.Files.isSymbolicLink(d.toPath()) ? null : d.listFiles();
        if (in == null) return best;
        for (File f : in) {
            if (f.isFile() && f.getName().equals(name) && (best == null || f.lastModified() > best.lastModified())) best = f;
            else if (f.isDirectory()) best = newest(f, depth + 1, best, name);
        }
        return best;
    }
}
