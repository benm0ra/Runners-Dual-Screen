package com.thorgarage.launcher;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Standalone JDK 17 checks using only disposable Wine profiles. */
public final class SaveVaultTest {
    private static final String COMPANY = "AppData/LocalLow/PLANET JEM SOFTWARE/";
    private static final String ALPHA = "NIGHT-RUNNERS PRIVATE ALPHA";
    private static final String PROLOGUE = "NIGHT-RUNNERS PROLOGUE PATREON";
    private static final String ROOT = "runners-v1/alpha/" + ALPHA + "/";
    private static final String SAVE = "SaveFile.es3";
    private static int passed;

    private final Path temp;
    private final File user, vault;
    private final Path alpha, other, prologue, incoming;

    private SaveVaultTest(Path temp) throws IOException {
        this.temp = temp;
        user = temp.resolve("wine-user").toFile();
        vault = temp.resolve("snapshots").toFile();
        alpha = Files.createDirectories(user.toPath().resolve(COMPANY + ALPHA));
        other = Files.createDirectories(user.toPath().resolve(COMPANY + ALPHA + " copy"));
        prologue = Files.createDirectories(user.toPath().resolve(COMPANY + PROLOGUE));
        incoming = temp.resolve("incoming.zip");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
        passed++;
    }

    private interface Operation { void run() throws IOException; }

    private static void reject(String message, Operation op) {
        try { op.run(); }
        catch (IOException expected) { passed++; return; }
        throw new AssertionError("Expected rejection: " + message);
    }

    private void roundTrip() throws IOException {
        Files.writeString(other.resolve(SAVE), "unrelated");
        Files.writeString(prologue.resolve(SAVE + ".bac"), "older edition");
        Files.writeString(alpha.resolve("Player.log"), "not a save");
        reject("logs alone", () -> SaveVault.backup(user, vault, "alpha"));
        Files.writeString(alpha.resolve("Settings.es3"), "options");
        reject("settings alone", () -> SaveVault.backup(user, vault, "alpha"));
        Files.write(alpha.resolve(SAVE), new byte[0]);
        reject("zero-byte save", () -> SaveVault.backup(user, vault, "alpha"));
        check(SaveVault.latest(vault, "alpha") == null, "failed backup became latest");

        byte[] original = {0, 1, 2, -1, 0};
        Files.write(alpha.resolve(SAVE), original);
        Path sidecar = Files.createDirectories(alpha.resolve("slots")).resolve("車.dat");
        Files.writeString(sidecar, "sidecar");
        File snapshot = SaveVault.backup(user, vault, "alpha");
        reject("slot zero", () -> SaveVault.storeSlot(user, vault, "alpha", 0));
        reject("slot eleven", () -> SaveVault.slot(vault, "alpha", 11));
        File named = SaveVault.storeSlot(user, vault, "alpha", 10);
        check(!SaveVault.slot(vault, "prologue", 10).exists(), "slots must be separate");
        byte[] saved = Files.readAllBytes(named.toPath());
        Files.write(alpha.resolve(SAVE), new byte[0]);
        reject("invalid slot replacement", () -> SaveVault.storeSlot(user, vault, "alpha", 10));
        check(Arrays.equals(saved, Files.readAllBytes(named.toPath())), "failed write lost previous slot");
        Files.writeString(alpha.resolve(SAVE), "another lap");
        SaveVault.storeSlot(user, vault, "alpha", 10);
        check(!Arrays.equals(saved, Files.readAllBytes(named.toPath())), "slot overwrite");
        Files.write(alpha.resolve(SAVE), original);
        Files.copy(snapshot.toPath(), incoming);
        check(snapshot.equals(SaveVault.latest(vault, "alpha")), "latest alpha");
        try (ZipFile zip = new ZipFile(snapshot)) {
            check(zip.stream().allMatch(e -> e.getName().startsWith(ROOT)), "cross-game disclosure");
            check(zip.getEntry(ROOT + SAVE) != null, "missing main save");
            check(zip.getEntry(ROOT + "slots/車.dat") != null, "nested Unicode name");
        }
        File old = SaveVault.backup(user, vault, "prologue");
        check(old.equals(SaveVault.latest(vault, "prologue")), "prologue .es3.bac");
        check(snapshot.equals(SaveVault.latest(vault, "alpha")), "edition history crossed");
        reject("different edition", () -> SaveVault.restore(user, vault, "alpha", old));

        Files.writeString(alpha.resolve(SAVE), "newer");
        Files.delete(sidecar);
        Files.writeString(alpha.resolve("stale.dat"), "stale");
        File safety = SaveVault.restore(user, vault, "alpha", incoming.toFile());
        check(safety != null && safety.isFile(), "safety copy missing");
        check(Arrays.equals(original, Files.readAllBytes(alpha.resolve(SAVE))), "binary round trip");
        check(Files.readString(sidecar).equals("sidecar"), "nested sidecar");
        check(!Files.exists(alpha.resolve("stale.dat")), "stale file survived replacement");
        check(safety.equals(SaveVault.latest(vault, "alpha")), "safety snapshot not latest");
        SaveVault.restore(user, vault, "alpha", safety);
        check(Files.readString(alpha.resolve(SAVE)).equals("newer"), "rollback");
        check(Files.readString(alpha.resolve("stale.dat")).equals("stale"), "rollback sidecar");
        check(Files.readString(other.resolve(SAVE)).equals("unrelated"), "unrelated game modified");
        check(Files.readString(prologue.resolve(SAVE + ".bac")).equals("older edition"), "other edition modified");

        File fresh = Files.createDirectory(temp.resolve("clean-user")).toFile();
        File prior = SaveVault.restore(fresh, vault, "alpha", incoming.toFile());
        check(prior == null, "empty profile should have no prior snapshot");
        check(Arrays.equals(original, Files.readAllBytes(fresh.toPath().resolve(COMPANY + ALPHA + "/" + SAVE))),
                "fresh install restore");

        Path standard = Files.createDirectories(fresh.toPath().resolve(COMPANY + "NIGHT-RUNNERS PROLOGUE"));
        Files.writeString(standard.resolve(SAVE), "standard");
        reject("Patreon over standard", () -> SaveVault.restore(fresh, vault, "prologue", old));
        check(Files.readString(standard.resolve(SAVE)).equals("standard"), "wrong Prologue overwritten");
        Path patron = Files.createDirectories(fresh.toPath().resolve(COMPANY + PROLOGUE));
        Files.writeString(patron.resolve(SAVE), "patron");
        reject("ambiguous Prologue folders", () -> SaveVault.backup(fresh, vault, "prologue"));

        File latest = null;
        for (int i = 0; i < 7; i++) latest = SaveVault.backup(user, vault, "alpha");
        check(latest.equals(SaveVault.latest(vault, "alpha")), "newest save after rotation");
        try (var paths = Files.list(latest.getParentFile().toPath())) {
            check(paths.filter(p -> p.toString().endsWith("-save.zip")).count() == 5, "regular backup limit");
        }
        check(safety.isFile(), "rotation deleted safety snapshot");
        check(named.isFile(), "rotation deleted named slot");
        File undoSlot = SaveVault.restore(user, vault, "alpha", named);
        check(Files.readString(alpha.resolve(SAVE)).equals("another lap"), "named save did not load");
        SaveVault.restore(user, vault, "alpha", undoSlot);
        check(Files.readString(alpha.resolve(SAVE)).equals("newer"), "slot restore undo");
        check(old.isFile(), "rotation crossed edition boundary");
    }

    private void rejectIncoming(String message) throws IOException {
        reject(message, () -> SaveVault.restore(user, vault, "alpha", incoming.toFile()));
        check(Files.readString(alpha.resolve(SAVE)).equals("newer"), message + " modified live save");
        check(Files.readString(other.resolve(SAVE)).equals("unrelated"), message + " escaped save root");
    }

    private static void entry(ZipOutputStream out, String name) throws IOException {
        out.putNextEntry(new ZipEntry(name));
        out.write(42);
        out.closeEntry();
    }

    private void malformedArchives() throws IOException {
        byte[] bytes = Files.readAllBytes(incoming);
        Files.write(incoming, Arrays.copyOf(bytes, bytes.length - 22));
        rejectIncoming("missing ZIP end record");
        // Flip one bit of the first recorded CRC without changing the payload.
        int central = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                .getInt(bytes.length - 22 + 16);
        bytes[central + 16] ^= 1;
        Files.write(incoming, bytes);
        rejectIncoming("incorrect ZIP checksum");
        for (String name : new String[] {
                ROOT + "../" + ALPHA + " copy/" + SAVE, ROOT + "..\\escape.es3",
                ROOT + "savefile.ES3", ROOT + "nested//bad", ROOT + "C:/escape.es3",
                "runners-v1/alpha/" + PROLOGUE + "/" + SAVE, "runners-v2/alpha/" + ALPHA + "/" + SAVE,
                "runners-v1/prologue/" + PROLOGUE + "/" + SAVE, "profile/Documents/private"
        }) {
            try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(incoming))) {
                entry(out, ROOT + SAVE);
                entry(out, name);
            }
            rejectIncoming(name);
        }
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(incoming))) {
            entry(out, ROOT + "Player.log");
        }
        rejectIncoming("log-only import");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(incoming))) {
            entry(out, ROOT + SAVE);
            for (int i = 0; i < 2048; i++) entry(out, ROOT + i);
        }
        rejectIncoming("entry limit");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(incoming))) {
            out.putNextEntry(new ZipEntry(ROOT + SAVE));
            byte[] zeros = new byte[1024 * 1024];
            for (int i = 0; i < 129; i++) out.write(zeros);
        }
        rejectIncoming("expanded size limit");
    }

    private void links() throws IOException {
        Path link = alpha.resolve("linked");
        try { Files.createSymbolicLink(link, other); }
        catch (UnsupportedOperationException | IOException e) {
            System.out.println("Symbolic link check skipped: " + e.getMessage());
            return;
        }
        reject("linked game folder", () -> SaveVault.backup(user, vault, "alpha"));
    }

    /** The game's own app.info decides the folder names. Runs last, because it changes them for good. */
    private void learned() throws IOException {
        File fresh = Files.createDirectory(temp.resolve("renamed-user")).toFile();
        Path game = Files.createDirectories(fresh.toPath().resolve("AppData/LocalLow/New Name Inc/Night-Runners 4"));
        Files.writeString(game.resolve(SAVE), "renamed");
        Path info = temp.resolve("app.info");
        Files.writeString(info, "bad/../name\nx");
        SaveVault.learn("alpha", info.toFile());
        reject("unsafe app.info ignored", () -> SaveVault.backup(fresh, vault, "alpha"));
        Files.writeString(info, "New Name Inc\nNight-Runners 4");
        SaveVault.learn("alpha", info.toFile());
        File zip = SaveVault.backup(fresh, vault, "alpha");
        Files.writeString(game.resolve(SAVE), "later");
        SaveVault.restore(fresh, vault, "alpha", zip);
        check(Files.readString(game.resolve(SAVE)).equals("renamed"), "names from app.info");
    }

    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory("runners-vault-");
        try {
            SaveVaultTest test = new SaveVaultTest(temp);
            test.roundTrip();
            test.malformedArchives();
            test.links();
            test.learned();
            System.out.println("SaveVault: " + passed + " checks passed");
        } finally {
            try (var paths = Files.walk(temp)) {
                for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
    }
}
