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
