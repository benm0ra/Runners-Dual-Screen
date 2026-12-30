package com.thorgarage.launcher;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.zip.*;

/** A Runners ZIP belongs to exactly one Unity product. Call off the UI thread, while Wine is stopped. */
public final class SaveVault {
    public static final long MAX_ZIP_BYTES = 132L * 1024 * 1024;
    private static final long MAX_BYTES = 128L * 1024 * 1024;
    private static final int MAX_FILES = 2048;
    private static final String ALPHA = "NIGHT-RUNNERS PRIVATE ALPHA";
    private static final String PROLOGUE = "NIGHT-RUNNERS PROLOGUE";
    private static final String PATREON = PROLOGUE + " PATREON";

    private static volatile String company = "PLANET JEM SOFTWARE";
    private static final Map<String, String> PRODUCTS = new java.util.concurrent.ConcurrentHashMap<>();

    private SaveVault() {}

    /** Unity names the save folder after the two lines in the game's app.info, so trust those over the usual names above. */
    static void learn(String kind, File appInfo) {
        try {
            List<String> lines = Files.readAllLines(appInfo.toPath());
            String maker = lines.get(0).trim(), product = lines.get(1).trim();
            validate(maker);
            validate(product);
            if (maker.indexOf('/') >= 0 || product.indexOf('/') >= 0) return;
            company = maker;
            PRODUCTS.put(kind, product);
        } catch (IOException | RuntimeException ignored) {} // missing or odd, so keep the usual names
    }

    private static boolean allowed(String kind, String product) {
        String learned = PRODUCTS.get(kind);
        if (learned != null) return learned.equals(product);
        return "alpha".equals(kind) ? ALPHA.equals(product)
                : "prologue".equals(kind) && (PROLOGUE.equals(product) || PATREON.equals(product));
    }

    private static void check(boolean ok, String message) throws IOException {
        if (!ok) throw new IOException(message);
    }

    private static void noLink(File f) throws IOException {
        check(!Files.isSymbolicLink(f.toPath()), "Save paths cannot contain symbolic links.");
    }

    private static File folder(File parent, String name, boolean create) throws IOException {
        File dir = new File(parent, name);
        noLink(dir);
        if (create && !dir.isDirectory()) Files.createDirectory(dir.toPath());
        check(dir.isDirectory(), "Missing save folder: " + name + ". Start the game and save first.");
        return dir;
    }

    private static File company(File user, boolean create) throws IOException {
        noLink(user);
        // Wine may link folders elsewhere. Never traverse an alias out of this container.
        File ancestor = user.getParentFile();
        for (String part : new String[]{"users", "drive_c", ".wine"}) {
            if (ancestor == null || !part.equals(ancestor.getName())) break;
            noLink(ancestor);
            ancestor = ancestor.getParentFile();
        }
        check(user.isDirectory(), "Wine profile missing. Run the game first.");
        File dir = user;
        for (String name : new String[]{"AppData", "LocalLow", company})
            dir = folder(dir, name, create);
        return dir;
    }

    private static File vault(File root, String kind) throws IOException {
        check("alpha".equals(kind) || "prologue".equals(kind), "Unknown game edition.");
        noLink(root);
        check(root.isDirectory() || root.mkdirs(), "Cannot create the backup folder.");
        return folder(root, kind, true);
    }

    private static File[] snapshots(File dir) throws IOException {
        File[] files = dir.listFiles(f -> f.getName().matches("[0-9]{13,16}-(save|before-restore)\\.zip")
                && !Files.isSymbolicLink(f.toPath()) && f.isFile());
        check(files != null, "Cannot list saved backups.");
        Arrays.sort(files, Comparator.comparing(File::getName).reversed());
        return files;
    }

    // Polling the status screen must not wait on a large ZIP write. Only final ZIPs are listed.
    public static File latest(File root, String kind) throws IOException {
        check("alpha".equals(kind) || "prologue".equals(kind), "Unknown game edition.");
        noLink(root);
        File dir = new File(root, kind);
        noLink(dir);
        if (!dir.exists()) return null;
        File[] files = snapshots(dir);
        return files.length == 0 ? null : files[0];
    }

    public static synchronized File backup(File user, File root, String kind) throws IOException {
        return snapshot(user, root, kind, 0);
    }

    public static File slot(File root, String kind, int number) throws IOException {
        check(number >= 1 && number <= 10, "Invalid slot number.");
        File file = new File(vault(root, kind), "slot-" + number + ".zip");
        noLink(file);
        return file;
    }

    public static synchronized File storeSlot(File user, File root, String kind, int number) throws IOException {
        slot(root, kind, number);
        return snapshot(user, root, kind, number);
    }

    private static File snapshot(File user, File root, String kind, int number) throws IOException {
        File dir = vault(root, kind);
        File parent = company(user, false);
        String learned = PRODUCTS.get(kind), product = learned != null ? learned : ALPHA;
        if (learned == null && "prologue".equals(kind)) {
            File standard = new File(parent, PROLOGUE), patron = new File(parent, PATREON);
            check(!standard.exists() || !patron.exists(), "Both Prologue folders exist. Cannot safely choose a save.");
            product = standard.exists() ? PROLOGUE : PATREON;
        }
        return archive(folder(parent, product, false), dir, kind, false, number);
    }

    private static File archive(File source, File dir, String kind, boolean safety, int number) throws IOException {
        File temp = File.createTempFile("pending-", ".tmp", dir);
        try {
            Limits limits = new Limits();
            try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(temp)))) {
                pack(source, "", "runners-v1/" + kind + "/" + source.getName() + "/", zip, limits);
            }
            if (safety && limits.names.isEmpty()) return null;
            check(safety || limits.progress(), "No Night-Runners progress found. Save in the game first.");
            check(temp.length() <= MAX_ZIP_BYTES, "The save archive is too large.");
            if (number != 0) {
                File slot = slot(dir.getParentFile(), kind, number);
                Files.move(temp.toPath(), slot.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                return slot;
            }
            File[] previous = snapshots(dir);
            long time = System.currentTimeMillis();
            if (previous.length > 0)
                time = Math.max(time, Long.parseLong(previous[0].getName().split("-")[0]) + 1);
            File result = new File(dir, time + (safety ? "-before-restore.zip" : "-save.zip"));
            Files.move(temp.toPath(), result.toPath(), StandardCopyOption.ATOMIC_MOVE);
            if (!safety) {
                int keep = 4;
                for (File old : previous)
                    if (old.getName().endsWith("-save.zip") && keep-- <= 0) old.delete();
            }
            return result;
        } finally { temp.delete(); }
    }

    private static void pack(File folder, String relative, String prefix, ZipOutputStream zip, Limits limits)
            throws IOException {
        File[] children = folder.listFiles();
        check(children != null, "Could not read the save folder.");
        for (File file : children) {
            noLink(file);
            String path = relative + file.getName();
            validate(path);
            if (file.isDirectory()) {
                pack(file, path + "/", prefix, zip, limits);
            } else {
                check(Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS), "Unexpected save file type.");
                zip.putNextEntry(new ZipEntry(prefix + path));
                try (InputStream in = new FileInputStream(file)) {
                    limits.copy(path, in, zip, null);
                }
                zip.closeEntry();
            }
        }
    }

    private static void validate(String path) throws IOException {
        String[] parts = path.split("/", -1);
        check(parts.length <= 16 && path.length() <= 512, "Save path too long.");
        for (String part : parts)
            check(!part.isEmpty() && !part.endsWith(".") && !part.endsWith(" ")
                    && part.indexOf('\\') < 0 && part.indexOf(':') < 0 && part.indexOf(0) < 0,
                    "Unsafe file name in save.");
    }

    private static final class Limits {
        final Set<String> names = new HashSet<>();
        final byte[] buffer = new byte[65536];
        long bytes;
        private boolean es3, goodEs3, other;

        /** The game saves as .es3. If one is there but empty, the save is damaged, whatever else is in the folder. */
        boolean progress() { return es3 ? goodEs3 : other; }

        void copy(String path, InputStream in, OutputStream out, ZipEntry entry) throws IOException {
            String key = path.toLowerCase(Locale.ROOT);
            check(names.size() < MAX_FILES && names.add(key), "Duplicate or too many save files.");
            CRC32 crc = new CRC32();
            long size = 0;
            int n;
            while ((n = in.read(buffer)) != -1) {
                size += n;
                bytes += n;
                check(bytes <= MAX_BYTES, "Save data exceeds 128 MiB.");
                crc.update(buffer, 0, n);
                out.write(buffer, 0, n);
            }
            if (entry != null) check(size == entry.getSize() && crc.getValue() == entry.getCrc(), "Corrupt backup.");
            String name = key.substring(key.lastIndexOf('/') + 1);
            if (!name.startsWith("settings.") && name.matches(".*\\.es3(\\.bac)?")) {
                es3 = true;
                goodEs3 |= size > 0;
            } else if (size > 0 && name.matches(".*\\.(sav|save|dat|bin)")) other = true;
        }
    }

    /** Whether this build has progress of its own already, so nothing older is put over it. */
    static boolean hasProgress(File user, String kind) {
        File[] games;
        try { games = company(user, false).listFiles(); } catch (IOException e) { return false; } // the game never ran here
        if (games != null) for (File game : games) if (allowed(kind, game.getName())) {
            Limits limits = new Limits();
            try (ZipOutputStream nowhere = new ZipOutputStream(new ByteArrayOutputStream() { @Override public void write(byte[] b, int at, int n) {} })) {
                pack(game, "", "", nowhere, limits);
            } catch (IOException e) { return true; } // something is there that can't be judged, so leave it alone
            if (limits.progress()) return true;
        }
        return false;
    }

    private static String unpack(File file, String kind, File stage, boolean safety) throws IOException {
        String prefix = "runners-v1/" + kind + "/";
        String product = null;
        Limits limits = new Limits();
        try (ZipFile zip = new ZipFile(file)) {
            check(zip.size() > 0 && zip.size() <= MAX_FILES, "Empty backup or too many files.");
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                String name = e.getName();
                check(name.startsWith(prefix) && !e.isDirectory(), "Choose a Runners backup for this edition.");
                int split = name.indexOf('/', prefix.length());
                check(split > 0, "Missing game folder in backup.");
                String game = name.substring(prefix.length(), split);
                check(allowed(kind, game) && (product == null || product.equals(game)), "Wrong game edition.");
                product = game;
                String path = name.substring(split + 1);
                validate(path);
                File out = new File(stage, path);
                File parent = out.getParentFile();
                check(parent.isDirectory() || parent.mkdirs(), "Cannot create restore folder.");
                try (InputStream in = zip.getInputStream(e);
                     OutputStream stream = Files.newOutputStream(out.toPath(), java.nio.file.StandardOpenOption.CREATE_NEW)) {
                    limits.copy(path, in, stream, e);
                }
            }
        } catch (IllegalArgumentException e) { throw new IOException("Unreadable backup.", e); }
        check(product != null && (safety || limits.progress()), "The backup has no game progress.");
        return product;
    }

    public static synchronized File restore(File user, File root, String kind, File zip) throws IOException {
        noLink(zip);
        check(zip.isFile() && zip.length() <= MAX_ZIP_BYTES, "Backup missing or too large.");
        File dir = vault(root, kind);
        boolean safety = zip.getParentFile() != null && zip.getParentFile().equals(dir)
                && zip.getName().matches("[0-9]{13,16}-before-restore\\.zip");
        File parent = company(user, true);
        File stage = Files.createTempDirectory(parent.toPath(), ".restore-").toFile();
        File old = new File(parent, stage.getName() + "-old");
        try {
            String product = unpack(zip, kind, stage, safety);
            File live = new File(parent, product);
            noLink(live);
            if (PRODUCTS.get(kind) == null && "prologue".equals(kind)) {
                File other = new File(parent, product.equals(PATREON) ? PROLOGUE : PATREON);
                check(live.exists() || !other.exists(), "This backup is for a different Prologue build.");
            }
            File previous = null;
            if (live.exists()) {
                previous = archive(live, dir, kind, true, 0);
                Files.move(live.toPath(), old.toPath(), StandardCopyOption.ATOMIC_MOVE);
            }
            try {
                Files.move(stage.toPath(), live.toPath(), StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException failure) {
                if (old.exists()) Files.move(old.toPath(), live.toPath(), StandardCopyOption.ATOMIC_MOVE);
                throw failure;
            }
            remove(old);
            return previous;
        } finally { remove(stage); }
    }

    private static void remove(File file) {
        if (!Files.isSymbolicLink(file.toPath()) && file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) remove(child);
        }
        file.delete();
    }
}
