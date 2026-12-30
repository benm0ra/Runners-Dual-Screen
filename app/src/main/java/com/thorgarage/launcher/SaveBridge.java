package com.thorgarage.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;

import com.winlator.cmod.container.Container;
import com.winlator.cmod.container.ContainerManager;
import com.winlator.cmod.xenvironment.ImageFs;

import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Local snapshots are private. Only a user-selected document crosses the app boundary. */
public final class SaveBridge {
    static volatile boolean working;
    private static final int PICK = 4750;
    private static File vault(Context c) { return new File(c.getNoBackupFilesDir(), "saves"); }

    private static File profile(Container container) throws IOException {
        if (container == null || !Engine.CONTAINER.equals(container.getName()))
            throw new IOException("Finish engine setup first.");
        return new File(container.getRootDir(), ".wine/drive_c/users/" + ImageFs.USER);
    }

    static String status(Screen s, String kind) {
        if (!Screen.known(kind)) return "{}";
        try {
            File latest = SaveVault.latest(vault(s), kind);
            org.json.JSONArray slots = new org.json.JSONArray();
            for (int n = 1; n <= 10; n++) {
                File f = SaveVault.slot(vault(s), kind, n);
                slots.put(new JSONObject().put("time", f.lastModified())
                    .put("label", f.isFile() ? s.prefs().getString(kind + ".slot." + n, "") : ""));
            }
            return new JSONObject().put("slots", slots).put("busy", working)
                .put("auto", s.prefs().getBoolean(kind + ".autoSave", true))
                .put("autoNote", s.prefs().getString(kind + ".saveNote", ""))
                .put("latest", latest == null ? "" : latest.getName())
                .put("time", latest == null ? 0 : latest.lastModified()).toString();
        } catch (Exception e) { return "{}"; }
    }

    /** Called on the engine exit worker after Wine stops and before process restart. */
    public static void onGameExit(Context c, Container container, String kind) {
        if (!Screen.known(kind)) return;
        SharedPreferences prefs = c.getSharedPreferences("garage", Context.MODE_PRIVATE);
        if (!prefs.getBoolean(kind + ".autoSave", true)) return;
        String note;
        try {
            learn(c, kind);
            SaveVault.backup(profile(container), vault(c), kind);
            note = "";
        } catch (Exception e) { note = "The last automatic backup didn't work. " + reason(e); }
        prefs.edit().putString(kind + ".saveNote", note).commit();
        keep(c);
    }

    // ---- the copy outside the app, which survives an uninstall. See Safe.
    static File safe() { return new File(Screen.home(), "backup"); }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("garage", Context.MODE_PRIVATE); }
    private static boolean allowed(Context c) { return c.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED; }

    /** Brings that copy up to date. Not on the UI thread. */
    static synchronized void keep(Context c) {
        SharedPreferences p = prefs(c);
        if (!allowed(c)) return;
        String note = "";
        try {
            if (p.getString("safe.id", "").isEmpty()) {
                if (Safe.index(safe()) != null) return; // an earlier install's. The person decides first
                p.edit().putString("safe.id", java.util.UUID.randomUUID().toString()).commit();
            }
            JSONObject about = new JSONObject().put("id", p.getString("safe.id", "")).put("v", 1).put("data", p.getString("data", "{}")), builds = new JSONObject();
            for (String k : Safe.KINDS) {
                JSONObject names = new JSONObject();
                for (int n = 1; n <= 10; n++) if (!p.getString(k + ".slot." + n, "").isEmpty()) names.put("" + n, p.getString(k + ".slot." + n, ""));
                builds.put(k, new JSONObject().put("exe", p.getString(k + ".exePath", "")).put("upload", p.getString(k + ".upload", ""))
                    .put("auto", p.getBoolean(k + ".autoSave", true)).put("names", names));
            }
            if (!Safe.keep(vault(c), safe(), about.put("builds", builds))) note = "Another install uses that folder now.";
        } catch (Exception e) { note = "The last copy didn't work. " + reason(e); }
        if (!note.equals(p.getString("safe.note", ""))) p.edit().putString("safe.note", note).commit();
    }

    /** For the page: whether the copy is kept, and what an earlier install left behind. */
    static String safeState(Context c) {
        try {
            SharedPreferences p = prefs(c);
            JSONObject o = new JSONObject().put("on", allowed(c)).put("note", p.getString("safe.note", "")).put("dir", Screen.home().getName() + "/backup");
            JSONObject old = allowed(c) && p.getString("safe.id", "").isEmpty() ? Safe.index(safe()) : null;
            if (old == null) return o.toString();
            JSONObject times = new JSONObject();
            for (String k : Safe.KINDS) {
                File f = Safe.newest(safe(), k);
                if (f != null) times.put(k, f.getName().startsWith("slot") ? f.lastModified() : Long.parseLong(f.getName().split("-")[0]));
            }
            return o.put("found", new JSONObject().put("saves", times).put("data", old.optString("data", "{}"))).toString();
        } catch (Exception e) { return "{}"; }
    }

    /** Takes over what an earlier install left: saves, slots, their names and where the games are. The page adds the tunes, then calls bringDone. */
    static void bring(Screen s) {
        if (blocked(s, "safe")) return;
        working = true;
        Context c = s.getApplicationContext();
        new Thread(() -> {
            String error = "";
            try {
                JSONObject old = Safe.index(safe()), builds = old == null ? null : old.optJSONObject("builds");
                if (old == null) throw new IOException("The copy isn't there any more.");
                JSONObject went = Safe.bring(safe(), vault(c));
                SharedPreferences p = prefs(c);
                SharedPreferences.Editor e = p.edit().putInt("safe.left", went.optInt("left"));
                String waiting = "";
                for (String k : Safe.KINDS) {
                    waiting += k + " ";
                    JSONObject b = builds == null ? null : builds.optJSONObject(k), names = b == null ? null : b.optJSONObject("names"), moved = went.optJSONObject(k);
                    if (b != null && !b.optBoolean("auto", true)) e.putBoolean(k + ".autoSave", false);
                    if (names != null && moved != null) for (int n = 1; n <= 10; n++) {
                        String name = names.optString("" + n);
                        if (moved.has("" + n) && !name.isEmpty()) e.putString(k + ".slot." + moved.getInt("" + n), name.substring(0, Math.min(name.length(), 40)));
                    }
                }
                e.putString("safe.waiting", waiting.trim()).commit();
                for (String k : Safe.KINDS) {
                    JSONObject b = builds == null ? null : builds.optJSONObject(k);
                    String exe = b == null ? "" : b.optString("exe");
                    if (!p.getString(k + ".exePath", "").isEmpty() || !exe.endsWith(".exe") || !exe.startsWith(Screen.internal().getPath() + "/") || !Core.pathIsLaunchable(exe) || !new File(exe).isFile()) continue;
                    Core.Game g = Core.findGame(new File(exe).getParentFile());
                    if (g != null && new File(g.dir, g.exe).getPath().equals(exe)) Screen.remember(p, k, g, b.optString("upload"));
                }
                settle(c);
            } catch (Exception e) { error = reason(e); }
            finally { working = false; }
            Screen.post("safe", error);
        }, "Runners-saves").start();
    }

    /** bring is complete, or the person wants a fresh start. Either way the folder is this install's from now on. */
    static void bringDone(Context c, boolean fresh) {
        new Thread(() -> {
            SharedPreferences p = prefs(c);
            try {
                JSONObject old = Safe.index(safe());
                if (fresh || p.getInt("safe.left", 0) > 0) Safe.aside(safe());
                p.edit().putString("safe.id", fresh || old == null ? java.util.UUID.randomUUID().toString() : old.optString("id")).remove("safe.left").commit();
                keep(c);
            } catch (Exception e) { p.edit().putString("safe.note", reason(e)).commit(); }
        }, "Runners-safe").start();
    }

    /** Puts brought-back progress where the game looks for it. That place only exists once the engine is set up, so it may have to wait. */
    static synchronized void settle(Context c) {
        SharedPreferences p = prefs(c);
        String waiting = p.getString("safe.waiting", "");
        if (waiting.isEmpty() || Engine.progress >= 0 || !Engine.ready(c)) return;
        try {
            Container box = new ContainerManager(c).getContainerById(Engine.container(c));
            File user = profile(box);
            if (new File(box.getRootDir(), ".wine/drive_c").isDirectory()) user.mkdirs(); // Windows hasn't started here yet
            for (String k : waiting.split(" ")) {
                learn(c, k);
                File zip = Safe.newest(vault(c), k);
                try { if (zip != null && !SaveVault.hasProgress(user, k)) SaveVault.restore(user, vault(c), k, zip); }
                catch (IOException e) { p.edit().putString(k + ".saveNote", "Your progress from before is under Latest backup, but couldn't be put back by itself. " + reason(e)).commit(); }
            }
            p.edit().remove("safe.waiting").commit();
        } catch (Exception e) { android.util.Log.w("Runners", "Couldn't put the saves back yet", e); }
    }

    /** When the app opens: finishes what was cut off, then brings the copy up to date. */
    static void start(Context c) {
        boolean unfinished = !working && !prefs(c).getString("safe.waiting", "").isEmpty();
        if (unfinished) working = true;
        new Thread(() -> {
            if (unfinished) try { settle(c); } finally { working = false; }
            keep(c);
        }, "Runners-safe").start();
    }

    private static boolean blocked(Screen s, String type) {
        if (!working && !Screen.busy && !Screen.playing && s.gameTask() == null) return false;
        Screen.post(type, "Quit the game and wait for setup or transfers to finish first.");
        return true;
    }

    /** The game's own files say what its save folder is called. */
    private static void learn(Context c, String kind) {
        String exe = c.getSharedPreferences("garage", Context.MODE_PRIVATE).getString(kind + ".exePath", "");
        if (exe.endsWith(".exe")) SaveVault.learn(kind, new File(exe.substring(0, exe.length() - 4) + "_Data/app.info"));
    }

    private static String reason(Exception e) {
        return e instanceof IOException && e.getMessage() != null ? e.getMessage() :
            "Check file access and available space, then try again.";
    }

    static void action(Screen s, String kind, String action) {
        if (!Screen.known(kind) || s != Screen.live || action == null) return;
        action(s, kind, action, 0, "");
    }

    static void action(Screen s, String kind, String action, int slot, String label) {
        if (!Screen.known(kind) || s != Screen.live || action == null || slot < 0 || slot > 10) return;
        boolean exporting = "export".equals(action);
        if ("enable".equals(action) || "disable".equals(action)) {
            boolean enable = "enable".equals(action);
            s.prefs().edit().putBoolean(kind + ".autoSave", enable).apply();
            Screen.post("saves", "");
        } else if (exporting || "import".equals(action)) {
            Intent pick = new Intent(exporting ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType(exporting ? "application/zip" : "*/*");
            if (exporting) pick.putExtra(Intent.EXTRA_TITLE, "Runners-" + kind + (slot == 0 ? "-" : "-slot-" + slot + "-") + System.currentTimeMillis() + ".zip");
            try {
                s.startActivityForResult(pick, PICK + slot * 4 + ("alpha".equals(kind) ? 0 : 2) + (exporting ? 1 : 0));
            } catch (Exception e) { Screen.post("saves", "This device has no file picker."); }
        } else if ("restore".equals(action) || "backup".equals(action)) run(s, kind, action, null, slot, label);
    }

    static boolean result(Screen s, int request, int result, Intent data) {
        int code = request - PICK;
        if (code < 0 || code > 43 || (code >= 4 && code % 2 == 0)) return false;
        Uri uri = data == null ? null : data.getData();
        if (result != Activity.RESULT_OK || uri == null) Screen.post("saves", "");
        else if (!"content".equals(uri.getScheme())) Screen.post("saves", "Pick a file from the list Android shows.");
        else run(s, code % 4 < 2 ? "alpha" : "prologue", code % 2 == 1 ? "export" : "import", uri, code / 4, "");
        return true;
    }

    private static synchronized void run(Screen s, String kind, String action, Uri uri, int slot, String label) {
        if (working || Screen.busy || Engine.progress >= 0 || Screen.playing || s.gameTask() != null) {
            Screen.post("saves", "Quit the game and wait for setup or transfers to finish first.");
            return;
        }
        working = true;
        Context c = s.getApplicationContext();
        new Thread(() -> {
            String message;
            try { message = perform(c, kind, action, uri, slot, label); }
            catch (Exception e) { message = reason(e); }
            finally { working = false; }
            Screen.post("saves", message);
            keep(c);
        }, "Runners-saves").start();
    }

    private static String perform(Context c, String kind, String action, Uri uri, int slot, String label) throws IOException {
        File root = vault(c);
        if ("export".equals(action)) {
            File latest = slot == 0 ? SaveVault.latest(root, kind) : SaveVault.slot(root, kind, slot);
            if (latest == null) throw new IOException("Create a backup first.");
            try (InputStream in = new FileInputStream(latest);
                 OutputStream out = c.getContentResolver().openOutputStream(uri, "wt")) {
                copy(in, out);
            }
            return "Exported. If you chose a cloud folder, let it finish uploading before you uninstall.";
        }
        learn(c, kind);
        File user = profile(new ContainerManager(c).getContainerById(Engine.container(c)));
        if ("backup".equals(action)) {
            if (slot > 0) {
                SaveVault.storeSlot(user, root, kind, slot);
                String name = label == null ? "" : label.trim();
                c.getSharedPreferences("garage", Context.MODE_PRIVATE).edit()
                    .putString(kind + ".slot." + slot, name.substring(0, Math.min(name.length(), 40))).apply();
                return "";
            }
            SaveVault.backup(user, root, kind);
            return "";
        }
        File temp = null;
        try {
            File zip;
            if ("import".equals(action)) {
                temp = File.createTempFile("restore-", ".zip", c.getCacheDir());
                try (InputStream in = c.getContentResolver().openInputStream(uri);
                     OutputStream out = new FileOutputStream(temp)) { copy(in, out); }
                zip = temp;
            } else zip = slot == 0 ? SaveVault.latest(root, kind) : SaveVault.slot(root, kind, slot);
            if (zip == null) throw new IOException("No backup for this edition.");
            File prior = SaveVault.restore(user, root, kind, zip);
            return Screen.title(kind) + " restored." + (prior == null ? "" : " What you had before is kept as the latest backup, so you can go back.");
        } finally { if (temp != null) temp.delete(); }
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        if (in == null || out == null) throw new IOException("Could not open this document.");
        byte[] buffer = new byte[65536];
        long total = 0;
        for (int n; (n = in.read(buffer)) != -1;) {
            if ((total += n) > SaveVault.MAX_ZIP_BYTES) throw new IOException("Backup is too large.");
            out.write(buffer, 0, n);
        }
        if (total == 0) throw new IOException("The file is empty.");
    }
}
