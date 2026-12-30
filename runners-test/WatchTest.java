package com.thorgarage.launcher;

import org.json.*;

/** Real lines from Wine, DXVK and Unity on an ARM machine, and what the app should make of them. */
public class WatchTest {
    static int n;
    static final String EXE = "NIGHT-RUNNERS PRIVATE ALPHA.exe";
    static void ok(boolean c, String m) { if (!c) throw new AssertionError(m); n++; System.out.println("ok  " + m); }
    static final String[] LOADING = {
        "0024:trace:loaddll:build_module Loaded L\"C:\\\\windows\\\\system32\\\\explorer.exe\" at 0000000140000000: builtin",
        "00a0:err:ntoskrnl:ZwLoadDriver failed to create driver L\"\\\\Registry\\\\Machine\\\\System\\\\CurrentControlSet\\\\Services\\\\winebth\": c00000e5",
        "00d0:err:wgl:X11DRV_OpenGLInit OpenGL support is disabled.",
        "0128:trace:loaddll:build_module Loaded L\"F:\\\\RunnersDualScreen\\\\games\\\\alpha\\\\" + EXE + "\" at 0000000140000000: native",
        "0128:trace:loaddll:build_module Loaded L\"F:\\\\RunnersDualScreen\\\\games\\\\alpha\\\\UnityPlayer.dll\" at 00006FFFF0000000: native",
        "info:  Game: " + EXE, "info:  DXVK: v2.3.1" };
    static final String NOVK = "err:   DxvkInstance: Required instance extensions not supported",
        CRASH = "wine: Unhandled page fault on read access to 0000000000000020 at address 0000005FF943A080 (thread 0128), starting debugger...",
        HELPER = CRASH.replace("0128", "0024"), OTHER = CRASH.replace("0128", "0144");
    static long t, cpu;
    static LaunchWatch start(boolean trying) { t = 0; cpu = 0; LaunchWatch w = new LaunchWatch(EXE, trying); for (String l : LOADING) w.line(t += 500, l); return w; }
    /** Runs on, looking every two seconds as the app does. load is processor use in percent of one core, fps pictures a second, or -1 for no counter. */
    static String run(LaunchWatch w, int seconds, boolean alive, int load, int fps) {
        String s = w.state();
        for (long end = t + seconds * 1000L; t < end; ) { t += 2000; cpu += load * 2; if (fps >= 0) w.frames(t, fps * 2); w.processes(t, alive, cpu); s = w.check(t); if (!s.equals("running")) return s; }
        return s;
    }
    static void was(LaunchWatch w, String state, String code, String m) { ok(w.state().equals(state) && w.code().equals(code), m + " [" + w.state() + " " + w.code() + " after " + t / 1000 + " s]"); }

    public static void main(String[] a) throws Exception {
        // The known failure: no Vulkan, then Unity crashes, and Wine's desktop stays open.
        LaunchWatch w = start(false); w.line(t += 100, NOVK); w.line(t += 900, CRASH); w.line(t += 100, "Unhandled exception: page fault on read access to 0x0000000000000020 in 64-bit code (0x00005ff943a080).");
        run(w, 60, true, 0, 0); was(w, "failed", "graphics", "no Vulkan is noticed, and named as the cause"); ok(t < 20_000, "within seconds, not after 90");
        JSONObject o = w.json("7", t); String log = o.getJSONArray("log").toString();
        ok(log.contains("DxvkInstance") && log.contains("page fault") && log.contains("DXVK: v2.3.1") && !log.contains("winebth") && !log.contains("OpenGL") && !log.contains("loaddll"), "keeps the lines that matter");
        w = start(true); w.line(t += 100, CRASH); run(w, 60, true, 100, 0); was(w, "failed", "crash", "a crash in the game counts even while something is busy");
        w = start(true); w.line(t += 100, HELPER); run(w, 60, true, 100, 0); was(w, "running", "", "a crash in one of Windows' helpers doesn't");
        w = start(true); w.line(t += 100, OTHER); run(w, 40, true, 100, 0); was(w, "running", "", "a crash in an unknown thread waits while the game is busy");
        w = start(true); w.line(t += 100, OTHER); run(w, 80, true, 0, 0); was(w, "failed", "crash", "and counts once everything goes quiet");
        w = start(true); w.line(t += 100, NOVK); run(w, 8, true, 50, 0); run(w, 60, true, 50, 30); was(w, "works", "", "a complaint is forgiven when the game draws after all");
        // The game's process.
        w = start(true); run(w, 10, true, 100, 0); run(w, 4, false, 0, 0); ok(w.state().equals("running"), "waits a moment, because a game may restart itself"); run(w, 24, false, 0, 0); was(w, "failed", "gone", "the game's process ending counts");
        w = start(true); run(w, 4, true, 100, 0); run(w, 60, false, 100, 0); was(w, "running", "", "unless something is still working hard, in case it was misread");
        w = start(true); run(w, 10, true, 100, 0); run(w, 4, false, 0, 0); run(w, 20, true, 100, 0); was(w, "running", "", "a game that restarts itself doesn't");
        w = start(false); w.ended(t += 3000, 1); was(w, "failed", "gone", "Windows closing before a picture counts"); ok(w.json("1", t).toString().contains("code 1"), "with its exit code");
        w = start(true); w.broke(t, "Cannot load selected OpenGL driver"); was(w, "failed", "engine", "the engine giving up counts");
        // Time.
        w = start(false); run(w, 84, true, 1, 0); ok(w.state().equals("running"), "waits 90 seconds"); run(w, 6, true, 1, 0); was(w, "failed", "quiet", "then says nothing is happening");
        w = start(false); run(w, 170, true, 60, 0); ok(w.state().equals("running"), "a slow start that's still working gets longer"); run(w, 20, true, 60, 0); was(w, "failed", "slow", "but no more than three minutes");
        w.again(t); run(w, 80, true, 0, 0); ok(w.state().equals("running"), "Keep waiting gives it another 90 seconds"); run(w, 6, true, 0, 30); run(w, 30, true, 50, 30); was(w, "works", "", "and it can still work out");
        w = new LaunchWatch(EXE, true); t = 0; run(w, 100, false, 0, -1); ok(w.state().equals("running"), "the first start may unpack files for a while before Windows says anything");
        // Pictures.
        w = start(true); run(w, 30, true, 90, 0); w.drawn(t); run(w, 16, true, 90, 30); ok(w.state().equals("running"), "a first picture alone isn't enough"); run(w, 10, true, 90, 30); was(w, "works", "", "it must keep running for 20 seconds");
        w = start(true); w.drawn(t += 1000); run(w, 12, true, 90, 30); run(w, 40, false, 0, 0); was(w, "failed", "closed", "closing right after the first picture isn't working");
        w = start(true); w.drawn(t += 1000); run(w, 12, true, 90, 30); w.line(t += 100, CRASH); run(w, 30, true, 0, 0); was(w, "failed", "closed", "nor is crashing then");
        w = start(true); w.drawn(t += 1000); run(w, 12, true, 90, 30); run(w, 600, true, 90, 0); was(w, "running", "", "a game that has drawn is never closed while it's alive");
        w = start(false); w.drawn(t += 1000); run(w, 30, true, 90, 30); w.line(t += 100, CRASH); run(w, 60, false, 0, 0); was(w, "works", "", "in normal use nothing happens after that");
        w = start(true); w.drawn(t += 1000); w.frames(t, 4); run(w, 100, true, 0, 0); was(w, "failed", "message", "Unity's own error window isn't the game");
        w = start(true); w.drawn(t += 1000); run(w, 600, true, 60, 0); was(w, "running", "", "but anything that keeps working after drawing is left alone");
        w = start(true); run(w, 6, true, 90, 0); w.drawn(t); for (int i = 0; i < 300; i++) { t += 2000; w.processes(t, true, cpu += 100); w.check(t); } was(w, "running", "", "without a frame counter it never guesses");
        w.closing(t); was(w, "unsure", "", "so closing it asks the person");
        // Stuck on a picture: the person judges.
        w = start(true); w.judge = true; w.drawn(t += 1000); run(w, 30, true, 90, 30); ok(!w.ready(t), "doesn't ask too soon"); run(w, 200, true, 90, 30); ok(w.ready(t) && w.state().equals("running"), "a picture alone never counts as working, and nothing is closed without an answer");
        w.answer(t, false); was(w, "failed", "stuck", "No goes on"); w = start(true); w.judge = true; w.drawn(t += 1000); run(w, 50, true, 90, 30); w.answer(t, true); was(w, "works", "", "Yes keeps it");
        // The person.
        w = start(true); run(w, 10, true, 90, 0); w.stop(t); was(w, "stopped", "", "Stop is remembered"); w.ended(t, 0); ok(w.state().equals("stopped"), "whatever happens after");
        w = start(true); w.closing(t); was(w, "stopped", "", "closing the game stops too");
        // Which process is the game.
        ok(LaunchWatch.isGame("F:\\RunnersDualScreen\\games\\alpha\\" + EXE + "\0-screen-width\0001280", EXE), "finds the game's process");
        ok(LaunchWatch.isGame("/data/data/x/opt/proton/bin/wine\0/storage/emulated/0/games/alpha/" + EXE + "\0-a", EXE), "also behind Wine's own name");
        ok(!LaunchWatch.isGame("winhandler.exe\0/dir\0/storage/emulated/0/games/alpha\0" + EXE + "\0-a", EXE), "not the one that starts it");
        ok(!LaunchWatch.isGame("/x/wine\0explorer\0/desktop=shell,1280x720\0winhandler.exe\0/dir\0/s\0" + EXE, EXE) && !LaunchWatch.isGame("", EXE) && !LaunchWatch.isGame("a.exe", ""), "nor the desktop");
        // The report.
        JSONObject f = new JSONObject("{\"kind\":\"alpha\",\"on\":false,\"tries\":[{\"text\":\"safest settings\",\"res\":\"failed\",\"secs\":9,\"why\":\"The game crashed while starting.\",\"set\":{\"dxvk\":\"1.10.3\"},\"log\":[\"err: one\"]},{\"text\":\"other\",\"res\":\"works\",\"set\":{}}]}");
        String r = LaunchWatch.history(f); ok(r.contains("Try 1: safest settings. failed after 9 s. The game crashed") && r.contains("| err: one") && r.contains("Try 2: other. works"), "the report lists every try");
        ok(LaunchWatch.history(null).isEmpty() && LaunchWatch.history(new JSONObject()).isEmpty(), "and nothing when there was no search");
        // The game's videos.
        java.io.File dir = java.nio.file.Files.createTempDirectory("vid").toFile(), exe = new java.io.File(dir, "G.exe"), st = new java.io.File(dir, "G_Data/StreamingAssets/a"); st.mkdirs();
        for (String v : new String[]{"intro.mp4", "b.WebM", "bank.bin"}) Core.write(new java.io.File(st, v), v);
        ok(Core.videos(exe) == 2, "finds loose videos"); ok(Core.setVideos(exe, true) == 2 && !new java.io.File(st, "intro.mp4").exists() && new java.io.File(st, "bank.bin").exists(), "sets only those aside");
        ok(Core.setVideos(exe, true) == 2 && st.list().length == 3, "twice changes nothing"); new java.io.File(st, "b.WebM" + Core.ASIDE).renameTo(new java.io.File(st, "b.WebM")); // as if cut off halfway
        ok(Core.setVideos(exe, false) == 0 && Core.read(new java.io.File(st, "intro.mp4")).equals("intro.mp4") && st.list().length == 3, "puts them back, also after being cut off halfway");
        Core.setVideos(exe, true); Core.write(new java.io.File(st, "intro.mp4"), "new"); Core.setVideos(exe, false); ok(Core.read(new java.io.File(st, "intro.mp4")).equals("new") && st.list().length == 4, "never over a newer file, and never deletes");
        ok(Core.videos(new java.io.File("/nowhere/x.exe")) == 0, "no folder, no videos");
        // Launch file.
        Core.Settings s = new Core.Settings(); s.extraArgs = "-screen-fullscreen 0"; ok(Core.unityArgs(s).equals("-screen-width 1280 -screen-height 720 -screen-fullscreen 0"), "window instead of full screen");
        s.dxvk = "wined3d"; String d = Core.shortcut("x", new java.io.File("/s/a.exe"), 1, s, ""); ok(d.contains("\ndxwrapper=wined3d\n") && d.contains("\ngraphicsDriver=freedreno\n") && !d.contains("version=wined3d"), "basic graphics translator");
        s = new Core.Settings(); s.steady = true; s.sound = false; s.otherDecoder = true; d = Core.shortcut("x", new java.io.File("/s/a.exe"), 1, s, "");
        ok(d.contains(";presentMode=fifo;") && d.contains("\nenvVars=TU_DEBUG=noconform,sysmem WINEDLLOVERRIDES=mmdevapi=d\n") && d.contains("\nbuiltinDecoder=ffmpeg\n"), "screen, sound and video settings arrive");
        d = Core.shortcut("x", new java.io.File("/s/a.exe"), 1, new Core.Settings(), ""); ok(d.contains(";presentMode=mailbox;") && !d.contains("mmdevapi") && !d.contains("builtinDecoder"), "and nothing changes without them");
        w = start(false); w.frames(t += 100, 4); ok(!w.counted(), "a few pictures aren't the game yet"); w.frames(t += 100, 40); ok(w.counted(), "many are, so the loading screen goes away even if the engine never recognised the window");
        System.out.println(n + " launch checks passed");
    }
}
