package com.thorgarage.launcher;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Night-Runners calls UiaDisconnectAllProviders, which tells screen readers that the game is closing. Proton 11's
 * uiautomationcore.dll doesn't have it, so Wine ends the game with a crash instead. This adds the name, by writing a longer
 * list of function names into the empty end of the file. It leads to UiaClientsAreListening, which is already there, takes
 * nothing, does nothing and returns 1, a success. No code is added: FEX only runs code up to the listed end of a file's
 * code section, which is what 1.12 got wrong. Only that exact file is ever changed.
 */
public final class WineFix {
    static final String DLL = "uiautomationcore.dll", NAME = "UiaDisconnectAllProviders", BEFORE = "UiaDisconnectProvider", SAME = "UiaClientsAreListening";
    /** Where things are in Proton 11.0-7's copy. In this file, positions and memory addresses are the same. */
    private static final int SIZE = 1572864, LIST = 0xa3da0, FREE = 0xa9400, COUNT = 98, WRONG = 0x60640;

    /** Safe to call before every launch. Returns "" when there was nothing to do, or what happened. */
    public static String apply(File wine, File prefix) {
        String said = "";
        for (File f : new File[] {new File(wine, "lib/wine/aarch64-windows/" + DLL), new File(prefix, "drive_c/windows/system32/" + DLL)}) try {
            if (f.isFile() && patch(f)) said = "Added a Windows function the game needs when it closes";
        } catch (IOException | RuntimeException e) { said = "Couldn't add the missing Windows function: " + e.getMessage(); } // never a reason not to launch
        return said;
    }

    static boolean patch(File f) throws IOException {
        if (f.length() != SIZE) return false;
        try (RandomAccessFile file = new RandomAccessFile(f, "r")) {
            int names = read(file, LIST + 24, 4).getInt();
            if (names != COUNT && (names != COUNT + 1 || read(file, added(file), 4).getInt() != WRONG)) return false; // done before, or another version
        }
        try (RandomAccessFile file = new RandomAccessFile(f, "rw")) {
            ByteBuffer d = read(file, LIST, 40);
            int count = d.getInt(20), functions = d.getInt(28), names = d.getInt(32), numbers = d.getInt(36);
            if (count == COUNT + 1) { // 1.12 did this, and led it to a place that can't run
                write(file, added(file), ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(find(file, SAME)).array());
                file.getFD().sync();
                return true;
            }
            if (count != COUNT) return false;
            ByteBuffer f0 = read(file, functions, COUNT * 4), n0 = read(file, names, COUNT * 4), o0 = read(file, numbers, COUNT * 2);
            int at = 0;
            while (at < COUNT && !name(file, n0.getInt(at * 4)).equals(BEFORE)) at++; // Windows looks names up in alphabetical order
            if (at == COUNT) return false;

            int text = FREE, newF = FREE + 32, newN = newF + (COUNT + 1) * 4, newO = newN + (COUNT + 1) * 4;
            ByteBuffer b = ByteBuffer.allocate(newO + (COUNT + 1) * 2 - FREE).order(ByteOrder.LITTLE_ENDIAN);
            b.put(NAME.getBytes(StandardCharsets.US_ASCII));
            b.position(newF - FREE);
            b.put(f0).putInt(find(file, SAME));
            for (int i = 0; i <= COUNT; i++) b.putInt(i == at ? text : n0.getInt((i < at ? i : i - 1) * 4));
            for (int i = 0; i <= COUNT; i++) b.putShort(i == at ? COUNT : o0.getShort((i < at ? i : i - 1) * 2));

            byte[] list = Arrays.copyOf(b.array(), 0xaa000 - FREE);
            // Only ever into empty space, or over what an earlier try left there when it was cut short.
            if (!freeFor(read(file, FREE, list.length).array(), list)) return false;
            write(file, FREE, list);
            file.getFD().sync();
            // The list itself goes last, so a write that is cut short leaves the file as it was.
            d.putInt(20, COUNT + 1).putInt(24, COUNT + 1).putInt(28, newF).putInt(32, newN).putInt(36, newO);
            write(file, LIST, d.array());
            return true;
        }
    }

    /** Where the added function's address is written. */
    private static int added(RandomAccessFile f) throws IOException { return read(f, LIST + 28, 4).getInt() + COUNT * 4; }
    /** Where a function starts. */
    private static int find(RandomAccessFile f, String name) throws IOException {
        ByteBuffer d = read(f, LIST, 40);
        for (int i = 0; i < d.getInt(24); i++) if (name(f, read(f, d.getInt(32) + i * 4, 4).getInt()).equals(name))
            return read(f, d.getInt(28) + 4 * read(f, d.getInt(36) + i * 2, 2).getShort(), 4).getInt();
        throw new IOException(name + " isn't there");
    }

    private static ByteBuffer read(RandomAccessFile f, int at, int size) throws IOException {
        byte[] b = new byte[size];
        f.seek(at);
        f.readFully(b);
        return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
    }
    private static void write(RandomAccessFile f, int at, byte[] b) throws IOException { f.seek(at); f.write(b); }
    private static boolean freeFor(byte[] there, byte[] mine) { for (int i = 0; i < there.length; i++) if (there[i] != 0 && there[i] != mine[i]) return false; return true; }
    private static String name(RandomAccessFile f, int at) throws IOException {
        byte[] b = read(f, at, 64).array();
        int n = 0;
        while (n < b.length && b[n] != 0) n++;
        return new String(b, 0, n, StandardCharsets.US_ASCII);
    }
}
