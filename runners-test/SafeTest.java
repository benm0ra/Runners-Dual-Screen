package com.thorgarage.launcher;

import org.json.JSONObject;
import java.io.File;
import java.nio.file.*;

/** The copy that survives an uninstall. */
public final class SafeTest {
    static int passed;
    static void ok(boolean c, String m) { if (!c) throw new AssertionError(m); passed++; }
    static File put(File root, String name, String text) throws Exception { File f = new File(root, name); f.getParentFile().mkdirs(); Files.write(f.toPath(), text.getBytes()); return f; }
    static String get(File root, String name) throws Exception { return new String(Files.readAllBytes(new File(root, name).toPath())); }
    static JSONObject about(String id, String data) throws Exception { return new JSONObject().put("id", id).put("data", data); }

    public static void main(String[] a) throws Exception {
        File t = Files.createTempDirectory("safe").toFile(), one = new File(t, "one"), dir = new File(t, "backup"), two = new File(t, "two");
        String s1 = "1700000000001-save.zip", s2 = "1700000000002-save.zip", r = "1700000000003-before-restore.zip";
        put(one, "alpha/" + s1, "first"); put(one, "alpha/slot-1.zip", "slot one").setLastModified(1700000000000L);
        ok(Safe.index(dir) == null && !Safe.foreign(dir, "A"), "nothing there at first");
        ok(Safe.keep(one, dir, about("A", "x")), "writes a copy");
        ok(get(dir, "alpha/" + s1).equals("first") && get(dir, "alpha/slot-1.zip").equals("slot one"), "with backups and slots");
        long made = new File(dir, "alpha/" + s1).lastModified(); Thread.sleep(15);
        Safe.keep(one, dir, about("A", "x")); ok(new File(dir, "alpha/" + s1).lastModified() == made, "doesn't copy what's already there");
        put(one, "alpha/" + s2, "second"); new File(one, "alpha/" + s1).delete(); put(one, "alpha/slot-1.zip", "slot TWO").setLastModified(1700000005000L);
        Safe.keep(one, dir, about("A", "y"));
        ok(!new File(dir, "alpha/" + s1).exists() && get(dir, "alpha/" + s2).equals("second"), "follows the app when it drops an old backup");
        ok(get(dir, "alpha/slot-1.zip").equals("slot TWO"), "a slot of the same size is noticed by its time");
        // uninstalled and installed again
        ok(Safe.foreign(dir, "") && Safe.foreign(dir, "B"), "a fresh install sees it isn't its own");
        ok(!Safe.keep(two, dir, about("B", "empty")) && Safe.index(dir).getString("data").equals("y") && get(dir, "alpha/" + s2).equals("second"), "and never writes over it");
        put(dir, "alpha/" + r, "undone"); put(dir, "alpha/evil.sh", "no"); put(dir, "alpha/slot-2.zip", "");
        JSONObject went = Safe.bring(dir, two);
        ok(get(two, "alpha/" + s2).equals("second") && get(two, "alpha/slot-1.zip").equals("slot TWO") && went.getInt("left") == 0, "brings it all back");
        ok(new File(two, "alpha/slot-1.zip").lastModified() == 1700000005000L, "with the time of each slot");
        ok(!new File(two, "alpha/evil.sh").exists() && !new File(two, "alpha/slot-2.zip").exists(), "but nothing else that is in the folder");
        ok(Safe.newest(two, "alpha").getName().equals(s2) && Safe.newest(two, "prologue") == null, "knows the newest progress, not what a restore replaced");
        ok(Safe.bring(dir, two).getJSONObject("alpha").getInt("1") == 1 && !new File(two, "alpha/slot-3.zip").exists(), "twice changes nothing");
        ok(Safe.keep(two, dir, about("A", "z")) && Safe.index(dir).getString("data").equals("z"), "after taking it over it carries on");
        // someone who already saved in the new install
        File three = new File(t, "three"); put(three, "alpha/slot-1.zip", "newer game");
        went = Safe.bring(dir, three);
        ok(get(three, "alpha/slot-1.zip").equals("newer game") && went.getJSONObject("alpha").getInt("1") == 2 && get(three, "alpha/slot-2.zip").equals("slot TWO"), "a taken slot is kept and the old one moves over");
        File four = new File(t, "four"); for (int i = 1; i <= 10; i++) put(four, "alpha/slot-" + i + ".zip", "full" + i);
        ok(Safe.bring(dir, four).getInt("left") == 1 && get(four, "alpha/slot-1.zip").equals("full1"), "says so when there's no room");
        // an empty app must not empty its own copy either
        ok(Safe.keep(new File(t, "gone"), dir, about("A", "z")) && get(dir, "alpha/" + s2).equals("second"), "an app that lost its backups doesn't delete the copies");
        Safe.aside(dir); ok(!dir.exists() && t.listFiles(f -> f.getName().startsWith("backup-old-"))[0].isDirectory(), "starting fresh keeps the old copy");
        put(dir, Safe.INDEX, "{broken"); ok(Safe.index(dir) == null && Safe.keep(two, dir, about("C", "n")) && Safe.index(dir).getString("id").equals("C"), "a damaged index is replaced");
        System.out.println(passed + " safe checks passed");
    }
}
