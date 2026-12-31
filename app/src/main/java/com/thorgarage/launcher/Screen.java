package com.thorgarage.launcher;

import android.Manifest;
import android.app.ActivityOptions;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Shows the page in assets/ and gives it access to files, Winlator and the battery. */
public abstract class Screen extends androidx.appcompat.app.AppCompatActivity {
    static final String PAGE = "file:///android_asset/runners/index.html";

    // Static so an import carries on if Android recreates the screen, for example when it moves between displays.
    static volatile boolean busy, cancel;
    static MainActivity live;
    static DashActivity dash;
    /** True from starting a game until the launcher is back in front. */
    static volatile boolean playing;
    /** The person closed the phone screen, so don't reopen it until they turn it on in Setup or open the app again. */
    static volatile boolean phoneClosed;
    /** From opening Android's installer until the launcher is back in front. */
    static volatile boolean installing;
    static final Handler UI = new Handler(Looper.getMainLooper());

    private WebView web;
    private boolean ready;
    volatile boolean editing;

    abstract String hash();

    /** Only the launcher itself has music. */
    void music(boolean on) {}
    void trackChanged() {}
    void typing(boolean on) {}
    private Mirror mirror;
    File track() { return new File(getFilesDir(), "menu-track"); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.setBackgroundColor(0xFF0C100E);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setTextZoom(100);
        web.addJavascriptInterface(new Bridge(), "Native");
        web.setWebViewClient(new WebViewClient() {
            @SuppressWarnings("deprecation")
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) { return true; } // only our own page, ever
            @Override public void onPageFinished(WebView v, String url) { ready = true; }
        });
        setContentView(web);
        web.loadUrl(PAGE + hash());
        web.requestFocus();
    }

    @Override protected void onResume() {
        super.onResume();
        send("resume", null);
    }

    @Override protected void onDestroy() {
        if (mirror != null) mirror.close();
        ready = false;
        web.destroy();
        super.onDestroy();
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) web.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    /** In the menus the phone may hold the controls, so it passes every button on to the launcher. */
    private Screen listener() { return this == dash && !editing && live != null ? live : this; }

    @Override public void onBackPressed() { if (listener() != this) listener().onBackPressed(); else if (ready) send("back", null); else finish(); }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { send("resume", null); }

    /** data is a String, JSONObject or null. */
    void send(String type, Object data) {
        if (!ready) return;
        String arg = data == null ? "null" : data instanceof String ? JSONObject.quote((String) data) : data.toString();
        web.evaluateJavascript("onNative(" + JSONObject.quote(type) + "," + arg + ")", null);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        String k = null;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_UP: k = "up"; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: k = "down"; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: if (!editing) k = "left"; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (!editing) k = "right"; break;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_BUTTON_A: k = "a"; break;
            case KeyEvent.KEYCODE_BUTTON_Y: k = "y"; break;
            case KeyEvent.KEYCODE_BUTTON_L1: k = "l1"; break;
            case KeyEvent.KEYCODE_BUTTON_R1: k = "r1"; break;
            case KeyEvent.KEYCODE_BUTTON_B:
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) onBackPressed();
                return true;
            default: break;
        }
        if (k == null) return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_DOWN && (k.length() > 2 || k.equals("up") || e.getRepeatCount() == 0)) listener().send("pad", k);
        return true;
    }

    // ---- facts about this device ---------------------------------------------

    SharedPreferences prefs() { return getSharedPreferences("garage", MODE_PRIVATE); }

    private static volatile boolean engineOk;
    /** Remembers a yes, because checking reads the container folder and the page asks often. */
    boolean engineReady() {
        if (!engineOk) engineOk = Engine.progress < 0 && Engine.ready(this);
        return engineOk;
    }

    boolean hasStorage() { return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED; }

    static File internal() { return Environment.getExternalStorageDirectory(); }
    /** Versions before 0.4 used the old app name. Keep that folder if it exists, so imported games stay put. */
    static File home() {
        File old = new File(internal(), "ThorGarage");
        return old.isDirectory() ? old : new File(internal(), "RunnersDualScreen");
    }
    static File managedDir(String kind) { return new File(new File(home(), "games"), kind); }
    static boolean known(String kind) { return "alpha".equals(kind) || "prologue".equals(kind); }
    static String title(String kind) { return kind.equals("alpha") ? "Private Alpha" : "Prologue"; }

    File exeOf(String kind) {
        String p = prefs().getString(kind + ".exePath", "");
        return p.isEmpty() ? null : new File(p);
    }

    Display[] displays() { return ((DisplayManager) getSystemService(Context.DISPLAY_SERVICE)).getDisplays(); }
    int here() { return getWindowManager().getDefaultDisplay().getDisplayId(); }

    /** Cores that can clock higher than the slowest group, for example 3-7 on the Snapdragon 8 Gen 2. */
    static String fastCores() {
        int n = Runtime.getRuntime().availableProcessors();
        long[] max = new long[n];
        long low = Long.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            BufferedReader r = null;
            try {
                r = new BufferedReader(new FileReader("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq"));
                max[i] = Long.parseLong(r.readLine().trim());
                low = Math.min(low, max[i]);
            } catch (Exception e) { return n == 8 ? "3,4,5,6,7" : ""; }
            finally { try { if (r != null) r.close(); } catch (IOException ignored) {} }
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) if (max[i] > low) b.append(b.length() == 0 ? "" : ",").append(i);
        return b.toString();
    }

    static Core.Settings settings(String json) throws JSONException {
        JSONObject o = new JSONObject(json);
        Core.Settings s = new Core.Settings();
        s.driver = o.getString("driver");
        s.resolution = o.getString("resolution");
        s.fps = o.getInt("fps");
        s.preset = o.getString("preset");
        s.dxvk = o.getString("dxvk");
        s.bigCores = o.getBoolean("bigCores");
        s.fastMemory = o.getBoolean("fastMemory");
        s.forceVulkan = o.getBoolean("forceVulkan");
        s.hud = o.getBoolean("hud");
        s.sharpen = o.getBoolean("sharpen");
        s.frameGen = o.getBoolean("frameGen");
        s.lowLatency = o.getBoolean("lowLatency");
        s.extraArgs = o.getString("extraArgs");
        s.steady = o.optBoolean("steady");
        s.sound = o.optBoolean("sound", true);
        s.otherDecoder = o.optBoolean("otherDecoder");
        return s;
    }

    static String readable(Exception e) {
        String m = String.valueOf(e.getMessage());
        if (e instanceof java.util.zip.ZipException || m.toLowerCase(Locale.ROOT).contains("compression method"))
            return "The zip is damaged, incomplete, or uses a format Android can't read. Download it again, or extract it yourself and import the folder. (" + m + ")";
        return m;
    }

    /** Reports to the page at most five times a second. */
    static Core.Progress progress(final String what) {
        return new Core.Progress() {
            long last = 0;
            public boolean at(long done, long total) {
                long now = System.currentTimeMillis();
                if (now - last > 200) {
                    last = now;
                    try { post("progress", new JSONObject().put("done", done).put("total", total).put("what", what)); } catch (JSONException ignored) {}
                }
                return !cancel;
            }
        };
    }

    /** Half-unpacked files from a run that was cut off. They can be as big as the game and block the next try. */
    static void clearUnfinished(String kind) { Core.delete(new File(managedDir(kind).getParentFile(), "." + kind + ".new")); }

    static Core.Game unpack(File zip, String kind) throws IOException {
        clearUnfinished(kind);
        long need = Core.unpackedSize(zip) + 200L * 1024 * 1024, free = internal().getUsableSpace();
        if (free < need) throw new IOException(String.format(Locale.US, "Unpacking needs %.1f GB and you have %.1f GB free.", need / 1e9, free / 1e9));
        File parent = managedDir(kind).getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Couldn't create " + parent);
        new File(home(), ".nomedia").createNewFile(); // keeps game textures out of the gallery
        return Core.install(zip, managedDir(kind), progress("Unpacking"));
    }

    /** signature says which itch.io upload this is, or "" when we can't know. */
    static void remember(SharedPreferences prefs, String kind, Core.Game g, String signature) throws IOException {
        if (g == null) throw new IOException("The game disappeared while importing. Try again.");
        videos(prefs, kind, false); // a folder that is about to be forgotten gets its files back
        prefs.edit().putString(kind + ".exePath", new File(g.dir, g.exe).getPath()).putString(kind + ".upload", signature)
            .putString(kind + ".unity", g.unity).putString(kind + ".backend", g.backend).apply();
    }

    /** Sets a build's loose videos aside or puts them back. It's noted before anything is renamed, so a crash can't make the app forget. */
    static synchronized void videos(SharedPreferences prefs, String kind, boolean aside) {
        String exe = prefs.getString(kind + ".exePath", "");
        if (!exe.endsWith(".exe") || !aside && !prefs.getBoolean(kind + ".aside", false)) return;
        if (aside) prefs.edit().putBoolean(kind + ".aside", true).commit();
        if (Core.setVideos(new File(exe), aside) == 0) prefs.edit().remove(kind + ".aside").commit();
    }

    JSONObject itchState() throws JSONException {
        SharedPreferences p = prefs();
        JSONObject o = new JSONObject().put("user", p.getString("itch.user", "")).put("checked", p.getLong("itch.checked", 0));
        for (String k : new String[]{"alpha", "prologue"}) {
            String latest = p.getString(k + ".latest", ""), have = p.getString(k + ".upload", "");
            o.put(k, new JSONObject().put("name", p.getString(k + ".latestName", "")).put("date", p.getString(k + ".latestDate", ""))
                .put("size", p.getLong(k + ".latestSize", 0)).put("note", p.getString(k + ".latestNote", ""))
                .put("available", !latest.isEmpty()).put("same", !latest.isEmpty() && latest.equals(have))
                .put("update", !latest.isEmpty() && !have.isEmpty() && !latest.equals(have)));
        }
        return o;
    }

    static void store(SharedPreferences p, String kind, Itch.Upload u) {
        p.edit().putString(kind + ".latest", u.signature()).putString(kind + ".latestName", u.name).putString(kind + ".latestDate", u.date)
            .putLong(kind + ".latestSize", u.size).putString(kind + ".latestNote", "").apply();
    }

    /** Asks itch.io about both builds. Returns an error for problems that affect both, such as no internet. */
    static String check(SharedPreferences p, String key) {
        Itch itch = new Itch(key);
        try {
            for (String k : new String[]{"alpha", "prologue"}) {
                try { store(p, k, itch.latest(k)); }
                catch (Itch.NoAccess e) { p.edit().putString(k + ".latest", "").putString(k + ".latestNote", e.getMessage()).apply(); }
            }
            p.edit().putLong("itch.checked", System.currentTimeMillis()).apply();
            return "";
        } catch (IOException e) { return network(e); }
    }

    String version() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; } }

    static void clearDownloads(File dir, String kind, String keep) {
        File[] all = dir.listFiles();
        if (all != null) for (File f : all) if (f.getName().startsWith(kind) && (keep == null || !f.getName().startsWith(keep))) f.delete();
    }

    private File updateDir() {
        File cache = getExternalCacheDir();
        return new File(cache != null ? cache : getCacheDir(), "upstream-update"); // a folder the installer is allowed to read
    }

    /** The newer version found by the last check, or null. */
    private JSONObject latest() {
        try {
            JSONObject u = new JSONObject(prefs().getString("update", ""));
            return Updates.compare(u.getString("version"), version()) > 0 ? u : null;
        } catch (JSONException e) { return null; }
    }

    private boolean updateReady(JSONObject u) { return Updates.file(updateDir(), u).length() == u.optLong("size"); }

    private JSONObject updateState() throws JSONException {
        JSONObject u = latest(), o = new JSONObject().put("current", version()).put("checked", prefs().getLong("update.checked", 0)).put("version", "");
        return u == null ? o : o.put("version", u.optString("version")).put("size", u.optLong("size")).put("notes", u.optString("notes")).put("ready", !busy && updateReady(u));
    }

    /** Android refuses these too, but with a message that doesn't say why. */
    @SuppressWarnings("deprecation")
    private String wrongApp(File apk) throws Exception {
        android.content.pm.PackageManager pm = getPackageManager();
        android.content.pm.PackageInfo mine = pm.getPackageInfo(getPackageName(), android.content.pm.PackageManager.GET_SIGNATURES),
            next = pm.getPackageArchiveInfo(apk.getPath(), android.content.pm.PackageManager.GET_SIGNATURES);
        if (next == null) return "Android can't read the update. Try again.";
        if (!mine.packageName.equals(next.packageName) || next.versionCode <= mine.versionCode) return "That release can't update this app.";
        if (next.signatures != null && next.signatures.length > 0 && !java.util.Arrays.equals(mine.signatures, next.signatures))
            return "That release is signed with a different key, so Android won't install it over this one.";
        return null;
    }

    static String network(IOException e) { return network(e, "itch.io"); }
    static String network(IOException e, String site) {
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException || e instanceof java.net.SocketTimeoutException)
            return "Couldn't reach " + site + ". Check the internet connection.";
        return readable(e);
    }

    /** Another screen's id, or -1 if this is the only one. */
    int otherThan(int id) {
        for (Display d : displays()) if (d.getDisplayId() != id) return d.getDisplayId();
        return -1;
    }

    void openPhone(int display) {
        if (display < 0) return;
        // The phone is a bonus: if this device refuses it, everything else still works.
        try { startActivity(new Intent(this, DashActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), on(display)); } catch (Exception ignored) {}
    }

    /**
     * Android gives the controller and keys to whichever screen opened something last. Opening an activity that is already
     * there changes nothing on it, but gives its screen the controls. While a game runs that's the game, otherwise the launcher.
     * Not while something else is open over the launcher, because that would close it.
     */
    void giveControlsBack(long wait) {
        UI.postDelayed(new Runnable() { public void run() {
            if (dash != null && dash.editing) return;
            try {
                if (playing && gameTask() != null) startActivity(new Intent(Screen.this, com.winlator.cmod.XServerDisplayActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), on(gameDisplay));
                else if (!playing && live != null && live.shown && !covered()) startActivity(new Intent(Screen.this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), on(live.here()));
            } catch (Exception e) { android.util.Log.w("Runners", "Couldn't hand the controls back", e); }
        } }, wait);
    }
    /** Something opened from the launcher is on top of it: Android's settings or installer, a file picker, a web page. */
    private boolean covered() {
        if (installing) return true;
        for (android.app.ActivityManager.AppTask t : ((android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE)).getAppTasks()) {
            try {
                android.content.ComponentName base = t.getTaskInfo().baseActivity, top = t.getTaskInfo().topActivity;
                if (base != null && top != null && base.getClassName().equals(MainActivity.class.getName()) && !top.equals(base)) return true;
            } catch (Exception ignored) {} // the task closed while we looked
        }
        return false;
    }
    static volatile int gameDisplay;
    /** Which build the open game screen belongs to, or null if this process hasn't started one. */
    private static volatile String openKind;

    android.app.ActivityManager.AppTask gameTask() {
        for (android.app.ActivityManager.AppTask t : ((android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE)).getAppTasks()) {
            try {
                android.content.ComponentName top = t.getTaskInfo().topActivity;
                if (top != null && top.getClassName().equals(com.winlator.cmod.XServerDisplayActivity.class.getName())) return t;
            } catch (Exception ignored) {} // the task closed while we looked
        }
        return null;
    }

    /** The game screen calls this whenever it comes to the front, however the person got back to it. */
    public static void gameInFront(android.app.Activity g) {
        playing = true;
        gameDisplay = g.getWindowManager().getDefaultDisplay().getDisplayId();
        if (dash != null && !dash.editing && dash.here() != gameDisplay) dash.keysPassBy(true);
    }

    private static volatile long browsing;
    /** True right after the game opened a web page over itself. It has to keep running then, or it never hears that a sign-in worked. */
    public static boolean leftForBrowser() { return android.os.SystemClock.elapsedRealtime() - browsing < 4000; }

    /** Where a sign-in returns to: only the kind of address and the server, never a code or a name. */
    private static String back(Uri page) {
        String all = Uri.decode(Uri.decode(page.toString()));
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("redirect_uri=([a-zA-Z][a-zA-Z0-9+.-]*://[^/?&#@]*)").matcher(all);
        return m.find() ? ". The sign-in returns to " + m.group(1) : "";
    }

    /** Opens a page for the game, on the other screen if there is one. The address isn't logged, because a sign-in's can be private. */
    public static void browse(final android.app.Activity game, String url) {
        final Uri page = Uri.parse(url);
        String scheme = String.valueOf(page.getScheme()).toLowerCase(java.util.Locale.ROOT);
        if (!scheme.equals("https") && !scheme.equals("http")) { RunLog.note("The game wanted to open something that isn't a web page, so it wasn't opened"); return; }
        game.runOnUiThread(new Runnable() { public void run() {
            int here = game.getWindowManager().getDefaultDisplay().getDisplayId(), other = -1;
            for (Display d : ((DisplayManager) game.getSystemService(Context.DISPLAY_SERVICE)).getDisplays()) if (d.getDisplayId() != here) { other = d.getDisplayId(); break; }
            Intent open = new Intent(Intent.ACTION_VIEW, page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            browsing = android.os.SystemClock.elapsedRealtime();
            try {
                if (other >= 0) try { game.startActivity(open, on(other)); RunLog.note("Opened a web page for the game on the other screen" + back(page)); return; } catch (RuntimeException e) { /* some browsers only open on the main screen */ }
                game.startActivity(open);
                RunLog.note("Opened a web page for the game" + back(page));
            } catch (RuntimeException e) {
                RunLog.note("No browser could open the game's web page");
                android.widget.Toast.makeText(game, "The game wants to open a web page, but no browser is installed.", android.widget.Toast.LENGTH_LONG).show();
            }
        } });
    }

    /** The keyboard only opens on the screen that has the controls. */
    void takeControls() {
        try { startActivity(new Intent(this, getClass()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), on(here())); } catch (Exception ignored) {}
    }

    boolean shown;
    // Behind a full screen game the page has nothing to draw, so it shouldn't.
    @Override protected void onStart() { super.onStart(); shown = true; web.onResume(); }
    @Override protected void onStop() { shown = false; web.onPause(); if (mirror != null) mirror.hide(); super.onStop(); }

    /** For a screen beside the game: touches work, but the controller and keys stay with the game. */
    void keysPassBy(boolean on) {
        int f = android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        if (on) getWindow().addFlags(f); else getWindow().clearFlags(f);
    }

    private static Bundle on(int display) {
        ActivityOptions o = ActivityOptions.makeBasic();
        // Added in Android 8; called by name because this is compiled against an older SDK.
        try { ActivityOptions.class.getMethod("setLaunchDisplayId", int.class).invoke(o, display); } catch (Exception ignored) {}
        return o.toBundle();
    }

    // ---- what the page can call (runs on a background thread) --------------------

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (!SaveBridge.result(this, request, result, data)) super.onActivityResult(request, result, data);
    }

    final class Bridge {
        // ---- saves
        @JavascriptInterface public String saves(String kind) { return SaveBridge.status(Screen.this, kind); }
        @JavascriptInterface public void saveAction(final String kind, final String action, final int slot, final String label) {
            UI.post(new Runnable() { public void run() { SaveBridge.action(Screen.this, kind, action, slot, label); } });
        }

        // ---- Auto Tune
        /** The test that's running, or the last one that finished. */
        @JavascriptInterface public String sample() {
            String now = FrameMeter.status();
            return now.isEmpty() ? prefs().getString("sample", "{}") : now;
        }
        @JavascriptInterface public void sampleStart() { FrameMeter.start(); }
        @JavascriptInterface public void quitGame() { RunLog.quit(); }

        // ---- finding settings that work
        /** How the launch that's running is going, or how the last one went. */
        @JavascriptInterface public String outcome() {
            String now = RunLog.outcome();
            return now.isEmpty() ? prefs().getString("outcome", "{}") : now;
        }
        @JavascriptInterface public void stopTry() { prefs().edit().commit(); RunLog.stopSearch(); } // on disk first, because the app restarts
        /** The person's answer to "Is it working?". */
        @JavascriptInterface public void answer(boolean yes) { RunLog.answer(yes); }
        @JavascriptInterface public int videos(String kind) { File exe = known(kind) ? exeOf(kind) : null; return exe == null ? 0 : Core.videos(exe); }
        /** Puts videos back unless the build's settings skip them. Not while a game is open. */
        @JavascriptInterface public void tidyVideos(String kind, boolean skip) { if (!skip && !playing && known(kind) && RunLog.outcome().isEmpty()) Screen.videos(prefs(), kind, false); }
        @JavascriptInterface public String drivers() { return Engine.drivers(Screen.this).toString(); }

        @JavascriptInterface public String getData() { return prefs().getString("data", "{}"); }
        /** Saves, and tells the other screen so both always show the same thing. */
        @JavascriptInterface public void setData(String json) {
            prefs().edit().putString("data", json).apply();
            UI.post(new Runnable() { public void run() {
                Screen other = Screen.this == live ? dash : live;
                if (other != null) other.send("sync", null);
            } });
        }
        @JavascriptInterface public void setEditing(final boolean on) {
            if (editing == on) return; // closing any sheet calls this, and handing over the controls pauses the game for a moment
            editing = on;
            runOnUiThread(new Runnable() { public void run() { typing(on); } });
        }

        /** Opens or closes the phone on whichever screen the launcher isn't using. */
        @JavascriptInterface public void companion(final boolean on, final boolean byHand) {
            if (byHand) phoneClosed = false; // using the switch in Setup overrides an earlier close
            runOnUiThread(new Runnable() { public void run() {
                if (!on) { if (dash != null) dash.finish(); return; }
                if ((dash == null || dash.isFinishing() || !dash.shown) && !phoneClosed) openPhone(otherThan(here()));
            } });
        }

        /** Lets the phone press a button on the launcher. */
        @JavascriptInterface public void toMain(final String command) {
            UI.post(new Runnable() { public void run() { if (live != null) live.send("cmd", command); } });
        }
        @JavascriptInterface public boolean hasMain() { return live != null; }

        @JavascriptInterface public String state() throws JSONException {
            JSONObject o = new JSONObject(), builds = new JSONObject();
            for (String k : new String[]{"alpha", "prologue"}) {
                File exe = exeOf(k);
                builds.put(k, new JSONObject().put("path", exe == null ? "" : exe.getPath())
                    .put("ok", exe != null && exe.isFile())
                    .put("ours", exe != null && exe.getPath().startsWith(managedDir(k).getPath() + "/"))
                    .put("unity", prefs().getString(k + ".unity", "unknown"))
                    .put("backend", prefs().getString(k + ".backend", "unknown")));
            }
            Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            JSONObject bat = new JSONObject().put("level", 0).put("temp", 0).put("charging", false);
            if (b != null) bat.put("level", b.getIntExtra("level", 0) * 100 / Math.max(1, b.getIntExtra("scale", 100)))
                .put("temp", b.getIntExtra("temperature", 0) / 10.0)
                .put("charging", b.getIntExtra("plugged", 0) != 0);
            return o.put("builds", builds).put("battery", bat).put("playing", playing).put("phoneClosed", phoneClosed).put("engine", new JSONObject().put("ready", engineReady()).put("progress", Engine.progress).put("error", Engine.error))
                .put("update", updateState()).put("storage", hasStorage()).put("displays", displays().length).put("busy", busy).put("itch", itchState()).put("newsAt", prefs().getLong("news.at", 0))
                .put("ownTrack", track().isFile()).put("beat", getResources().getIdentifier("menu", "raw", getPackageName()) != 0)
                .put("track", track().isFile() ? prefs().getString("track", "Your track") : getResources().getIdentifier("menu", "raw", getPackageName()) != 0 ? "Built-in beat" : "").toString();
        }

        @JavascriptInterface public void askStorage() {
            runOnUiThread(new Runnable() { public void run() {
                String[] p = {Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE};
                boolean asked = prefs().getBoolean("askedStorage", false);
                if (!asked || shouldShowRequestPermissionRationale(p[0])) {
                    prefs().edit().putBoolean("askedStorage", true).apply();
                    requestPermissions(p, 1);
                } else startActivity(new Intent("android.settings.APPLICATION_DETAILS_SETTINGS", Uri.parse("package:" + getPackageName())));
            } });
        }

        @JavascriptInterface public String list(String path, String mode) throws JSONException {
            File dir = path.isEmpty() ? Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) : new File(path);
            if (!dir.isDirectory()) dir = internal();
            boolean zips = mode.equals("zip") || mode.equals("driver");
            String wanted = zips ? ".*\\.zip" : mode.equals("audio") ? ".*\\.(mp3|m4a|ogg|flac|wav)" : null;
            JSONArray items = new JSONArray();
            File up = dir.getParentFile();
            if (up != null && up.canRead() && !dir.equals(internal())) items.put(entry("Up one folder", up, true));
            if (zips) for (File ext : getExternalFilesDirs(null)) {
                int cut = ext == null ? -1 : ext.getPath().indexOf("/Android/");
                if (cut < 0) continue;
                File card = new File(ext.getPath().substring(0, cut));
                if (!card.equals(internal()) && !card.equals(dir)) items.put(entry("microSD card", card, true));
            }
            List<File> found = new ArrayList<File>();
            File[] all = dir.listFiles();
            if (all != null) for (File f : all)
                if (!f.isHidden() && (f.isDirectory() || wanted != null && f.getName().toLowerCase(Locale.ROOT).matches(wanted))) found.add(f);
            Collections.sort(found, new Comparator<File>() { public int compare(File a, File b) {
                if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? 1 : -1; // zips first
                return a.getName().compareToIgnoreCase(b.getName());
            } });
            for (File f : found) items.put(entry(f.getName(), f, f.isDirectory()));
            return new JSONObject().put("name", dir.equals(internal()) ? "Internal storage" : dir.getName())
                .put("path", dir.getPath()).put("empty", found.isEmpty()).put("items", items).toString();
        }

        private JSONObject entry(String name, File f, boolean dir) throws JSONException {
            return new JSONObject().put("name", name).put("path", f.getPath()).put("dir", dir);
        }

        @JavascriptInterface public String inspect(String path, boolean zip) throws JSONException {
            JSONObject o = new JSONObject();
            File f = new File(path);
            try {
                if (zip) {
                    o.put("kind", Core.kindOfZip(f));
                    if (!busy) { clearUnfinished("alpha"); clearUnfinished("prologue"); }
                    long need = Core.unpackedSize(f), free = internal().getUsableSpace();
                    if (free < need + 200L * 1024 * 1024)
                        o.put("error", String.format(Locale.US, "This build needs %.1f GB and you have %.1f GB free.", need / 1e9, free / 1e9));
                    return o.toString();
                }
                Core.Game g = Core.findGame(f);
                if (g == null) return o.put("error", "Pick the folder that holds the Night-Runners .exe and its _Data folder.").toString();
                String exe = new File(g.dir, g.exe).getPath();
                if (!exe.startsWith(internal().getPath() + "/")) o.put("error", "Move the folder to internal storage first. Winlator can't reach the microSD card by default.");
                else if (!Core.pathIsLaunchable(exe)) o.put("error", "Rename the folder first. Winlator can't open a path with brackets, quotes, symbols like & or non-English letters in it.");
                return o.put("kind", Core.kindOf(g.exe)).toString();
            } catch (Exception e) { return o.put("error", readable(e)).toString(); }
        }

        @JavascriptInterface public void importBuild(final String path, final String kind, final boolean zip) {
            if (busy || !known(kind)) return;
            busy = true;
            cancel = false;
            final SharedPreferences prefs = prefs();
            new Thread(new Runnable() { public void run() {
                String error = null;
                boolean stopped = false;
                try {
                    Core.Game g;
                    if (zip) g = unpack(new File(path), kind); else g = Core.findGame(new File(path));
                    remember(prefs, kind, g, "");
                } catch (Core.Cancelled e) { stopped = true; }
                catch (Exception e) { error = readable(e); }
                busy = false;
                if (stopped || error != null) post("importError", error); else post("imported", kind);
            } }).start();
            runOnUiThread(new Runnable() { public void run() { if (live != null) live.keepAwake(); } });
        }

        @JavascriptInterface public void cancelImport() { cancel = true; }

        @JavascriptInterface public void remove(final String kind) {
            if (busy || !known(kind)) return;
            File exe = exeOf(kind);
            Screen.videos(prefs(), kind, false);
            prefs().edit().remove(kind + ".exePath").remove(kind + ".upload").apply();
            if (exe == null || !exe.getPath().startsWith(managedDir(kind).getPath() + "/")) return;
            busy = true; // blocks a new import until the old files are gone
            new Thread(new Runnable() { public void run() {
                try {
                    File gone = new File(managedDir(kind).getParentFile(), "." + kind + ".new"); // so half a game is never found again
                    clearUnfinished(kind);
                    Core.delete(managedDir(kind).renameTo(gone) ? gone : managedDir(kind));
                } finally { busy = false; post("resume", null); }
            } }).start();
        }

        private String shortcut(String kind, Core.Settings s, int container) {
            return Core.shortcut("Night-Runners " + title(kind), exeOf(kind), container, s, fastCores());
        }

        /** Returns "" when started, "dash" when this screen should become the dashboard, or an error to show. */
        @JavascriptInterface public String launch(String kind, String json, boolean wantDash, boolean swap) {
            try {
                if (SaveBridge.working) return "Your saves are still being copied. Try again in a moment.";
                File exe = known(kind) ? exeOf(kind) : null;
                if (exe == null || !exe.isFile()) return "The game files are missing. Import the build again.";
                int container = Engine.container(Screen.this);
                if (container == 0) return "Setup hasn't finished yet.";
                android.app.ActivityManager.AppTask open = gameTask();
                if (open != null && openKind == null) open.finishAndRemoveTask(); // left over from before the app was closed
                else if (open != null && !openKind.equals(kind)) return title(openKind) + " is still open. Go back to it and quit first.";
                JSONObject o = new JSONObject(json);
                // Going back to a game that is still open changes nothing about it, so its files and its log stay as they are.
                boolean back = o.optBoolean("back") && open != null && kind.equals(openKind) && !RunLog.outcome().isEmpty();
                Core.Settings s = settings(json);
                if (!back) Core.setThreads(exe, new JSONObject(json).optBoolean("threads"));
                if (!back) Screen.videos(prefs(), kind, o.optBoolean("skipVideos"));
                File dir = new File(home(), "launch");
                if (!dir.isDirectory() && !dir.mkdirs()) return "Couldn't create " + dir;
                File f = new File(dir, "Night-Runners " + title(kind) + ".desktop");
                if (!back) {
                    FileOutputStream out = new FileOutputStream(f);
                    try { out.write(shortcut(kind, s, container).getBytes("UTF-8")); } finally { out.close(); }
                }

                Intent game = new Intent(Screen.this, com.winlator.cmod.XServerDisplayActivity.class)
                    .putExtra("runnersEdition", kind).putExtra("container_id", container).putExtra("shortcut_path", f.getPath()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                String run = o.optString("runId");
                game.putExtra("runId", run).putExtra("runExe", exe.getName()).putExtra("runAsk", o.optBoolean("ask")).putExtra("runJudge", o.optBoolean("judge"));
                if (o.has("try")) game.putExtra("runTry", o.getString("try"));
                if (!back) prefs().edit().putString("outcome", new JSONObject().put("run", run).put("state", "running").toString()).commit(); // still there if the app is killed
                int second = otherThan(Display.DEFAULT_DISPLAY);
                gameDisplay = swap && second >= 0 ? second : Display.DEFAULT_DISPLAY;
                openKind = kind;
                playing = true;
                if (second < 0) { if (!back) test(json, false); startActivity(game); return ""; }
                int target = gameDisplay;
                boolean covered = here() == target;
                if (!back) test(json, wantDash);
                if (wantDash && covered && dash == null) openPhone(otherThan(target));
                final Screen beside = covered ? dash : Screen.this;
                if (beside != null) runOnUiThread(new Runnable() { public void run() { beside.keysPassBy(true); } });
                startActivity(game, on(target)); // last, so the game has the controls
                return wantDash && !covered ? "dash" : "";
            } catch (Exception e) {
                playing = false;
                FrameMeter.arm("", false, null);
                runOnUiThread(new Runnable() { public void run() { keysPassBy(false); if (dash != null) dash.keysPassBy(false); } });
                return readable(e);
            }
        }

        /** Gets ready to measure if this launch is an Auto Tune test. */
        private void test(String json, boolean phone) throws JSONException {
            final SharedPreferences p = prefs();
            p.edit().remove("sample").apply();
            FrameMeter.arm(new JSONObject(json).optString("sampleId"), phone, new FrameMeter.Done() {
                public void save(String result) { p.edit().putString("sample", result).commit(); } // quitting the game ends this process
            });
        }

        @JavascriptInterface public String report(String kind, String json) {
            int container = Engine.container(Screen.this);
            String r = "Runners Dual Screen " + version() + "\nDevice: " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE
                + "\nEngine: " + (Engine.ready(Screen.this) ? "ready" : "not ready " + Engine.error) + "\nScreens: " + displays().length + "\nBuild: " + title(kind)
                + "\nUnity: " + prefs().getString(kind + ".unity", "unknown") + " " + prefs().getString(kind + ".backend", "unknown") + "\nTune: " + json + "\n\n";
            try { r += exeOf(kind) == null ? "Not imported" : shortcut(kind, settings(json), container); }
            catch (Exception e) { r += e; }
            File saved = new File(RunLog.dir(), "report.txt");
            try { RunLog.dir().mkdirs(); Core.write(saved, r); } catch (IOException ignored) {} // the short version, in case the rest goes wrong
            try {
                r += LaunchWatch.history(new JSONObject(prefs().getString("data", "{}")).optJSONObject("find"));
                r += RunLog.summary(new File(com.winlator.cmod.xenvironment.ImageFs.find(Screen.this).getRootDir(), "home/xuser-" + container + "/.wine"), exeOf(kind) == null ? null : exeOf(kind).getParentFile());
                Core.write(saved, r);
            } catch (Exception | StackOverflowError | OutOfMemoryError e) { r += "\n" + e; }
            return r;
        }

        // ---- a part of the game's picture on the phone. See Mirror.
        /** at is the place on this page in pixels. part, if you chose one yourself, is a piece of the game's picture from 0 to 1. Both are x, y, width, height. */
        @JavascriptInterface public void mirror(String json) {
            try {
                JSONObject o = new JSONObject(json);
                org.json.JSONArray a = o.getJSONArray("at"), p = o.optJSONArray("part");
                final String which = o.optString("show");
                final android.graphics.Rect at = new android.graphics.Rect(a.getInt(0), a.getInt(1), a.getInt(0) + a.getInt(2), a.getInt(1) + a.getInt(3));
                final android.graphics.RectF part = p == null ? null : new android.graphics.RectF((float) p.getDouble(0), (float) p.getDouble(1), (float) (p.getDouble(0) + p.getDouble(2)), (float) (p.getDouble(1) + p.getDouble(3)));
                runOnUiThread(new Runnable() { public void run() { if (!playing || isDestroyed()) return; if (mirror == null) mirror = new Mirror(Screen.this); mirror.show(at, part, which); } });
            } catch (JSONException ignored) {}
        }
        @JavascriptInterface public void mirrorOff() { runOnUiThread(new Runnable() { public void run() { if (mirror != null) mirror.hide(); } }); }
        @JavascriptInterface public void mirrorShot() { runOnUiThread(new Runnable() { public void run() { Mirror.shot(Screen.this); } }); }

        /** {"url"} to open on a computer on the same Wi-Fi, or {"error"}. */
        @JavascriptInterface public String serve(String text) {
            JSONObject o = new JSONObject();
            try {
                try { o.put("url", ReportServer.start(text)); } catch (IOException e) { o.put("error", readable(e)); }
            } catch (JSONException ignored) {}
            return o.toString();
        }
        @JavascriptInterface public void serveStop() { ReportServer.stop(); }

        /** As a file, because it's too long for a chat message. */
        @JavascriptInterface public String share(String text) {
            try {
                File dir = updateDir(), f = new File(dir, "Runners report.txt"); // a folder other apps may be given a file from
                if (!dir.isDirectory() && !dir.mkdirs()) return "Couldn't save the report.";
                Core.write(f, text);
                Uri uri = androidx.core.content.FileProvider.getUriForFile(Screen.this, getPackageName() + ".tileprovider", f);
                Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, f.getName()).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                send.setClipData(ClipData.newRawUri("", uri));
                startActivity(Intent.createChooser(send, "Share report"));
                return "";
            } catch (Exception e) { return "Couldn't share the report. " + readable(e); }
        }

        // ---- the copy outside the app
        @JavascriptInterface public String safe() { return SaveBridge.safeState(Screen.this); }
        @JavascriptInterface public void safeBring() { SaveBridge.bring(Screen.this); }
        @JavascriptInterface public void safeDone(boolean fresh) { SaveBridge.bringDone(getApplicationContext(), fresh); }

        /** Games this app unpacked before it was uninstalled. They're still there, so they only need adding again. */
        @JavascriptInterface public String findGames() {
            org.json.JSONArray added = new org.json.JSONArray();
            if (busy || SaveBridge.working || !hasStorage()) return "[]";
            for (String k : Safe.KINDS) {
                if (exeOf(k) != null || !managedDir(k).isDirectory()) continue;
                try {
                    Core.Game g = Core.findGame(managedDir(k));
                    if (g == null || !Core.pathIsLaunchable(new File(g.dir, g.exe).getPath())) continue;
                    remember(prefs(), k, g, "");
                    added.put(k);
                } catch (Exception ignored) {} // not a whole game
            }
            return added.toString();
        }

        @JavascriptInterface public void copy(final String text) {
            runOnUiThread(new Runnable() { public void run() {
                ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Runners Dual Screen", text));
            } });
        }

        @JavascriptInterface public String paste() {
            ClipData c = ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).getPrimaryClip();
            return c == null || c.getItemCount() == 0 ? "" : String.valueOf(c.getItemAt(0).coerceToText(Screen.this));
        }

        @JavascriptInterface public void setUpEngine() {
            runOnUiThread(new Runnable() { public void run() {
                if (live != null) Engine.setUp(live, new Runnable() { public void run() {
                    if (Engine.progress < 0 && Engine.error.isEmpty() && !prefs().getString("safe.waiting", "").isEmpty()) {
                        SaveBridge.working = true; // so the game can't start before its saves are back
                        final Context c = getApplicationContext();
                        new Thread(new Runnable() { public void run() { try { SaveBridge.settle(c); } finally { SaveBridge.working = false; } } }).start();
                    }
                    post("engine", null);
                } });
            } });
        }
        /** Winlator's own screens, for touch controls and other advanced options. */
        @JavascriptInterface public void engineSettings() { startActivity(new Intent(Screen.this, com.winlator.cmod.MainActivity.class)); }
        @JavascriptInterface public String installDriver(String zip) { return Engine.installDriver(Screen.this, new File(zip)); }

        /** Copies the song into the app, so it keeps working if the original is moved. Returns "" or an error. */
        @JavascriptInterface public String setTrack(String path) {
            File from = new File(path), to = track(), tmp = new File(getFilesDir(), "menu-track.new");
            if (from.length() > 60L * 1024 * 1024) return "Pick a file under 60 MB.";
            try {
                java.io.FileInputStream in = new java.io.FileInputStream(from);
                try {
                    FileOutputStream out = new FileOutputStream(tmp);
                    try { byte[] b = new byte[1 << 16]; int n; while ((n = in.read(b)) > 0) out.write(b, 0, n); } finally { out.close(); }
                } finally { in.close(); }
                android.media.MediaPlayer test = android.media.MediaPlayer.create(Screen.this, Uri.fromFile(tmp));
                if (test == null) { tmp.delete(); return "Android can't play this file. Try an MP3."; }
                test.release();
                if (!tmp.renameTo(to)) return "Couldn't save the track.";
                prefs().edit().putString("track", from.getName()).apply();
                runOnUiThread(new Runnable() { public void run() { trackChanged(); } });
                return "";
            } catch (IOException e) { tmp.delete(); return String.valueOf(e.getMessage()); }
        }

        /** Back to the beat that comes with the app. */
        @JavascriptInterface public void clearTrack() {
            track().delete();
            prefs().edit().remove("track").apply();
            runOnUiThread(new Runnable() { public void run() { trackChanged(); } });
        }

        @JavascriptInterface public void sfx(String name) { Sounds.play(getApplicationContext(), name); }

        @JavascriptInterface public void music(final boolean on) {
            runOnUiThread(new Runnable() { public void run() { Screen.this.music(on); } });
        }

        @JavascriptInterface public String news() { return prefs().getString("news", "[]"); }
        @JavascriptInterface public void newsOpen(String url) {
            if (!News.allowed(url)) return;
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) {}
        }
        @JavascriptInterface public void newsFetch() {
            final SharedPreferences p = prefs();
            new Thread(new Runnable() { public void run() {
                String error = "";
                try { p.edit().putString("news", News.fetch().toString()).putLong("news.at", System.currentTimeMillis()).apply(); }
                catch (Exception e) { error = "Couldn't load new posts. Check the internet connection."; }
                post("news", error);
            } }).start();
        }

        /** Reads the key from the clipboard here, so the page never holds it, then clears the clipboard. */
        @JavascriptInterface public void itchConnect() {
            final String key = paste().trim();
            final SharedPreferences p = prefs();
            if (!Itch.looksLikeKey(key)) { post("itch", "Copy the API key on itch.io first, then come back and tap Paste key."); return; }
            new Thread(new Runnable() { public void run() {
                String error;
                try {
                    String user = new Itch(key).username();
                    Vault.save(p, key);
                    p.edit().putString("itch.user", user).apply();
                    copy("");
                    error = check(p, key);
                } catch (IOException e) { error = network(e); }
                catch (Exception e) { error = "Couldn't store the key safely on this device."; }
                post("itch", error);
            } }).start();
        }

        @JavascriptInterface public void itchCheck(final boolean quiet) {
            final SharedPreferences p = prefs();
            new Thread(new Runnable() { public void run() {
                String error = check(p, Vault.load(p));
                post(quiet ? "itchQuiet" : "itch", error);
            } }).start();
        }

        @JavascriptInterface public void itchDisconnect() {
            SharedPreferences.Editor e = prefs().edit().remove("itch.user").remove("itch.key").remove("itch.iv").remove("itch.checked");
            for (String k : new String[]{"alpha", "prologue"}) e.remove(k + ".latest").remove(k + ".latestNote");
            e.apply();
        }

        @JavascriptInterface public void itchDownload(final String kind) {
            if (busy || !known(kind)) return;
            busy = true;
            cancel = false;
            final SharedPreferences p = prefs();
            new Thread(new Runnable() { public void run() {
                String error = null;
                boolean stopped = false;
                try {
                    Itch itch = new Itch(Vault.load(p));
                    Itch.Upload u = itch.latest(kind);
                    store(p, kind, u);
                    // The upload's id is in the name, so an older version is never mistaken for this one.
                    File dir = new File(home(), "downloads"), zip = new File(dir, kind + "-" + Integer.toHexString(u.signature().hashCode()) + ".zip");
                    if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Couldn't create " + dir);
                    clearUnfinished(kind);
                    clearDownloads(dir, kind, zip.getName());
                    long got = Math.min(u.size, Math.max(zip.length(), Itch.part(u, zip).length()));
                    long need = u.size - got + u.size + 200L * 1024 * 1024, free = internal().getUsableSpace(); // the zip plus at least that much unpacked
                    if (free < need) throw new IOException(String.format(Locale.US, "This needs at least %.1f GB more and you have %.1f GB free.", need / 1e9, free / 1e9));
                    itch.download(u, zip, progress("Downloading"));
                    try { remember(p, kind, unpack(zip, kind), u.signature()); }
                    catch (java.util.zip.ZipException e) { zip.delete(); throw new IOException("The download was damaged. Try again to get a fresh copy."); }
                    clearDownloads(dir, kind, null); // kept until here, so running out of space doesn't mean downloading it all again
                } catch (Core.Cancelled e) { stopped = true; }
                catch (IOException e) { error = network(e); }
                catch (Exception e) { error = readable(e); }
                busy = false;
                if (stopped || error != null) post("importError", error); else post("imported", kind);
            } }).start();
            runOnUiThread(new Runnable() { public void run() { if (live != null) live.keepAwake(); } });
        }

        // ---- updates of this app, from its GitHub Releases page
        @JavascriptInterface public void updateCheck(final boolean quiet) {
            final SharedPreferences p = prefs();
            final String mine = version();
            new Thread(new Runnable() { public void run() {
                String error = null;
                try {
                    JSONObject u = Updates.newest(Itch.publicPage(Updates.API), mine);
                    p.edit().putString("update", u == null ? "" : u.toString()).putLong("update.checked", System.currentTimeMillis()).apply();
                } catch (IOException e) { error = network(e, "GitHub"); }
                catch (Exception e) { error = "GitHub sent an answer this app doesn't understand."; }
                post(quiet ? "updateQuiet" : "update", error);
            } }).start();
        }

        @JavascriptInterface public void updateDownload() {
            final JSONObject u = latest();
            if (busy || playing || u == null) return;
            busy = true;
            cancel = false;
            new Thread(new Runnable() { public void run() {
                String error = null;
                boolean stopped = false;
                try {
                    // Only a file that passed every check gets the final name, so being cut off never leaves one that looks ready.
                    File dir = updateDir(), apk = Updates.file(dir, u), fresh = new File(dir, apk.getName().replace(".apk", ".unchecked.apk"));
                    if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Couldn't create the download folder.");
                    clearDownloads(dir, "runners-", fresh.getName()); // leftovers of other versions
                    long size = u.optLong("size"), got = 0, free = dir.getUsableSpace();
                    File[] have = dir.listFiles();
                    if (have != null) for (File f : have) got = Math.max(got, f.length());
                    long need = Math.max(0, size - got) + size + 300L * 1024 * 1024; // the file, plus the copy Android makes to install it
                    if (free < need) throw new IOException(String.format(Locale.US, "The update needs %.1f GB free and you have %.1f GB.", need / 1e9, free / 1e9));
                    Updates.download(u, fresh, progress("Downloading the update"), progress("Checking the update"));
                    error = wrongApp(fresh);
                    if (error != null) fresh.delete();
                    else if (!fresh.renameTo(apk)) error = "Couldn't save the download. Try again.";
                } catch (Core.Cancelled e) { stopped = true; }
                catch (IOException e) { error = network(e, "GitHub"); }
                catch (Exception e) { error = readable(e); }
                busy = false;
                if (stopped || error != null) post("updateError", error); else post("updateReady", null);
            } }).start();
            runOnUiThread(new Runnable() { public void run() { if (live != null) live.keepAwake(); } });
        }

        @JavascriptInterface public boolean canInstall() { return getPackageManager().canRequestPackageInstalls(); }

        /**
         * Hands the checked file to Android's own installer. Returns "allow" when Android first needs permission for that,
         * and "later" when the launcher isn't in front, because Android ignores anything opened from the background.
         */
        @JavascriptInterface public String updateInstall() {
            JSONObject u = latest();
            if (u == null || playing || !updateReady(u)) return "The update isn't ready. Download it again.";
            try {
                MainActivity front = live;
                if (front == null || !front.visible) { waitToInstall(true); return "later"; }
                if (!canInstall()) {
                    waitToInstall(true);
                    startActivity(new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", Uri.parse("package:" + getPackageName())));
                    return "allow";
                }
                Uri file = androidx.core.content.FileProvider.getUriForFile(Screen.this, getPackageName() + ".tileprovider", Updates.file(updateDir(), u));
                installing = true;
                // In a task of its own, so it's still there to say how it went after Android closes this app to replace it.
                startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(file, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK), on(front.here()));
                return "";
            } catch (Exception e) { installing = false; waitToInstall(false); return "Android couldn't open its installer. " + readable(e); }
        }

        /** Kept on disk, because some Android versions close the app when that permission changes. */
        private void waitToInstall(boolean on) { prefs().edit().putLong("update.waiting", on ? System.currentTimeMillis() : 0).commit(); }

        /** True once, when the launcher is back and nothing stands in the way of an install that had to wait. */
        @JavascriptInterface public boolean updateWaiting() {
            long since = prefs().getLong("update.waiting", 0);
            if (since == 0) return false;
            waitToInstall(false);
            JSONObject u = latest();
            return System.currentTimeMillis() - since < 30 * 60000L && !playing && u != null && updateReady(u) && canInstall();
        }

        /** Once the new version runs, its download is only taking up space. */
        @JavascriptInterface public void updateTidy() {
            if (busy || latest() != null) return;
            new Thread(new Runnable() { public void run() { clearDownloads(updateDir(), "runners-", null); } }).start();
        }

        /** Only these addresses can be opened from the page. */
        @JavascriptInterface public void open(String which) {
            String url = "patreon".equals(which) ? "https://www.patreon.com/NightRunnersGame"
                : "steam".equals(which) ? "https://store.steampowered.com/app/2707900/"
                : "keys".equals(which) ? "https://itch.io/user/settings/api-keys"
                : "discord".equals(which) ? "https://discord.gg/night-runners"
                : "kickstarter".equals(which) ? "https://www.kickstarter.com/projects/night-runners/night-runners"
                : "itch".equals(which) ? "https://planet-jem.itch.io/night-runners-private-alpha" : null;
            if (url == null) return;
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) {}
        }

        @JavascriptInterface public void close() {
            if (Screen.this == dash) { phoneClosed = true; post("phoneClosed", null); }
            runOnUiThread(new Runnable() { public void run() { finish(); } }); }
    }

    /** Sends to whichever launcher screen is open now, which may not be the one that started the work. */
    static void post(final String type, final Object data) {
        UI.post(new Runnable() { public void run() {
            if (live == null) return;
            live.keepAwake();
            live.send(type, data);
        } });
    }

    /** The app found settings that work while the game runs. Either page can save them. */
    static void outcome() {
        Screen s = live;
        if (s == null || !s.ready) s = dash;
        if (s != null) s.send("outcome", null);
    }

    void keepAwake() {
        if (busy || Engine.progress >= 0) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
}
