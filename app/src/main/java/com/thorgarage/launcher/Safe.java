package com.thorgarage.launcher;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;

/**
 * A copy of everything that would be lost with the app, in a folder that Android leaves alone when the app is uninstalled.
 * The folder carries the id of the install that writes it. An install with another id only reads it, so a fresh one can never
 * replace the good copies with its own emptiness.
 */
final class Safe {
    static final String INDEX = "settings.json";
    static final String[] KINDS = {"alpha", "prologue"};
    private static final int SLOTS = 10;
    private static final String SNAPSHOT = "[0-9]{13,16}-(save|before-restore)\\.zip";

    private Safe() {}

    /** What the folder says about itself, or null when there is no usable copy. */
    static JSONObject index(File dir) {
        File f = new File(dir, INDEX);
        if (!f.isFile() || f.length() > 2 << 20) return null;
        try {
            JSONObject o = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            return o.optString("id").isEmpty() ? null : o;
        } catch (IOException | JSONException e) { return null; }
    }

    /** True when another install wrote it, usually this app before it was uninstalled. */
    static boolean foreign(File dir, String id) {
        JSONObject o = index(dir);
        return o != null && !o.optString("id").equals(id);
    }

    /** Brings the copy up to date. about holds the id and the settings. Does nothing in another install's folder. */
    static synchronized boolean keep(File vault, File dir, JSONObject about) throws IOException, JSONException {
        if (foreign(dir, about.getString("id"))) return false;
        JSONObject before = index(dir), slots = new JSONObject();
        for (String kind : KINDS) {
            File from = new File(vault, kind), to = new File(dir, kind);
            JSONObject had = before == null ? null : before.optJSONObject("slots"), times = new JSONObject();
            had = had == null ? null : had.optJSONObject(kind);
            File[] mine = snapshots(from);
            if (mine.length > 0 || slotIn(from)) folder(to);
            for (File f : mine) if (new File(to, f.getName()).length() != f.length()) copy(f, new File(to, f.getName()));
            if (mine.length > 0) for (File f : snapshots(to)) if (!new File(from, f.getName()).isFile()) f.delete(); // the app keeps only the last few
            for (int n = 1; n <= SLOTS; n++) {
                File f = slot(from, n), copy = slot(to, n);
                if (!f.isFile()) continue;
                long time = f.lastModified();
                if (copy.length() != f.length() || had == null || had.optLong("" + n) != time) copy(f, copy);
                times.put("" + n, time);
            }
            slots.put(kind, times);
        }
        String now = new JSONObject(about.toString()).put("slots", slots).toString();
        if (before == null || !now.equals(before.toString())) {
            folder(dir);
            File temp = new File(dir, INDEX + ".new");
            Files.write(temp.toPath(), now.getBytes(StandardCharsets.UTF_8));
            Files.move(temp.toPath(), new File(dir, INDEX).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        return true;
    }

    /**
     * Copies the saves back into the app. Never replaces one that is already there: a slot that's taken moves to a free one.
     * Returns where each slot went, like {"alpha":{"1":3}}, and "left" for how many found no place.
     */
    static synchronized JSONObject bring(File dir, File vault) throws IOException, JSONException {
        JSONObject o = index(dir), went = new JSONObject(), all = o == null ? null : o.optJSONObject("slots");
        int left = 0;
        for (String kind : KINDS) {
            File from = new File(dir, kind), to = new File(vault, kind);
            boolean[] used = new boolean[SLOTS + 1];
            JSONObject moved = new JSONObject(), times = all == null ? null : all.optJSONObject(kind);
            if (snapshots(from).length > 0 || slotIn(from)) folder(to);
            for (File f : snapshots(from)) if (usable(f) && !new File(to, f.getName()).exists()) copy(f, new File(to, f.getName()));
            for (int n = 1; n <= SLOTS; n++) {
                File f = slot(from, n);
                if (!usable(f)) continue;
                int at = 0;
                for (int i = 1; i <= SLOTS && at == 0; i++) if (!used[i] && same(f, slot(to, i))) at = i; // brought back before, but cut off
                if (at == 0 && !slot(to, n).exists()) at = n;
                for (int i = 1; i <= SLOTS && at == 0; i++) if (!slot(to, i).exists() && !usable(slot(from, i))) at = i;
                if (at == 0) { left++; continue; }
                used[at] = true;
                if (!slot(to, at).exists()) copy(f, slot(to, at));
                long time = times == null ? 0 : times.optLong("" + n);
                if (time > 0) slot(to, at).setLastModified(time);
                moved.put("" + n, at);
            }
            went.put(kind, moved);
        }
        return went.put("left", left);
    }

    /** Puts another install's copy out of the way without deleting it. */
    static synchronized void aside(File dir) throws IOException {
        if (!dir.isDirectory()) return;
        File to = new File(dir.getParentFile(), dir.getName() + "-old-" + System.currentTimeMillis());
        if (!dir.renameTo(to)) throw new IOException("Couldn't move the old copy.");
    }

    /** The newest progress for a build, or null. Copies made just before a restore don't count, because they were replaced on purpose. */
    static File newest(File root, String kind) {
        File best = null;
        for (File f : snapshots(new File(root, kind))) if (f.getName().endsWith("-save.zip")) best = f;
        for (int n = 1; n <= SLOTS && best == null; n++) if (slot(new File(root, kind), n).isFile()) best = slot(new File(root, kind), n);
        return best;
    }

    private static File slot(File dir, int n) { return new File(dir, "slot-" + n + ".zip"); }
    private static boolean slotIn(File dir) { for (int n = 1; n <= SLOTS; n++) if (slot(dir, n).isFile()) return true; return false; }
    private static boolean usable(File f) { return f.isFile() && !Files.isSymbolicLink(f.toPath()) && f.length() > 0 && f.length() <= SaveVault.MAX_ZIP_BYTES; }

    /** Oldest first. */
    private static File[] snapshots(File dir) {
        File[] all = dir.listFiles(f -> f.getName().matches(SNAPSHOT) && f.isFile() && !Files.isSymbolicLink(f.toPath()));
        if (all == null) return new File[0];
        Arrays.sort(all);
        return all;
    }

    private static boolean same(File a, File b) throws IOException {
        return b.isFile() && a.length() == b.length() && Arrays.equals(Files.readAllBytes(a.toPath()), Files.readAllBytes(b.toPath()));
    }

    private static void folder(File dir) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Couldn't create " + dir + ".");
    }

    /** Under its final name only once it's complete. */
    private static void copy(File from, File to) throws IOException {
        File temp = new File(to.getParentFile(), to.getName() + ".new");
        try {
            Files.copy(from.toPath(), temp.toPath(), StandardCopyOption.REPLACE_EXISTING);
            Files.move(temp.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally { temp.delete(); }
    }
}
