package com.thorgarage.launcher;

import java.io.File;
import java.nio.*;
import java.nio.file.*;
import java.util.*;

/** Runs the fix on Proton's real file, given as the argument, and reads the function list back the way Windows does. */
public class WineFixTest {
    static ByteBuffer b;
    static String text(int at) { StringBuilder s = new StringBuilder(); while (b.get(at) != 0) s.append((char) b.get(at++)); return s.toString(); }
    static void ok(boolean c, String m) { if (!c) throw new Error("FAIL " + m); System.out.println("ok  " + m); }
    static TreeMap<String, Integer> list(byte[] file, int at) {
        b = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        TreeMap<String, Integer> all = new TreeMap<>();
        String last = "";
        for (int i = 0; i < b.getInt(at + 24); i++) {
            String n = text(b.getInt(b.getInt(at + 32) + i * 4));
            if (n.compareTo(last) <= 0) throw new Error("FAIL not in order: " + n);
            all.put(last = n, b.getInt(b.getInt(at + 28) + 4 * b.getShort(b.getInt(at + 36) + i * 2)));
        }
        return all;
    }
    public static void main(String[] a) throws Exception {
        Path dir = Files.createTempDirectory("wine"), f = dir.resolve("x.dll");
        byte[] was = Files.readAllBytes(Paths.get(a[0]));
        Files.write(f, was);
        ok(WineFix.patch(f.toFile()), "Proton's file is the one this knows");
        byte[] now = Files.readAllBytes(f);
        TreeMap<String, Integer> before = list(was, 0xa3da0), after = list(now, 0xa3da0);
        Integer code = after.remove(WineFix.NAME);
        ok(code != null && !before.containsKey(WineFix.NAME), "the missing function is there now");
        ok((now[code] & 255) == 0x31 && (now[code + 1] & 255) == 0xc0 && (now[code + 2] & 255) == 0xc3, "and returns no error");
        ok(after.equals(before), "all " + before.size() + " others lead where they did");
        ok(list(was, 0xa2fe8).equals(list(now, 0xa2fe8)), "the list for ARM programs is untouched");
        ok(now.length == was.length && !WineFix.patch(f.toFile()) && Arrays.equals(now, Files.readAllBytes(f)), "a second launch changes nothing");
        byte[] half = now.clone();
        System.arraycopy(was, 0xa3da0, half, 0xa3da0, 40);          // the last step never happened
        Arrays.fill(half, 0xa9400 + 500, 0xa9400 + 900, (byte) 0);  // and neither did part of the one before
        Files.write(f, half);
        ok(WineFix.patch(f.toFile()) && Arrays.equals(now, Files.readAllBytes(f)), "a launch that was cut short is finished by the next");
        byte[] taken = was.clone(); taken[0xa9400 + 40] = 99;
        Files.write(f, taken);
        ok(!WineFix.patch(f.toFile()) && Arrays.equals(taken, Files.readAllBytes(f)), "and space that is in use is never written over");
        was[200000] ^= 1; byte[] other = Arrays.copyOf(was, was.length + 1);
        Files.write(f, other);
        ok(!WineFix.patch(f.toFile()) && Arrays.equals(other, Files.readAllBytes(f)), "another version is left alone");
        ok(WineFix.apply(new File(dir.toFile(), "none"), dir.toFile()).isEmpty(), "no file, no fuss");
    }
}
