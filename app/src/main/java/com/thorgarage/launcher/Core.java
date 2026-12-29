package com.thorgarage.launcher;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.Enumeration;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** File handling and launch-file writing. No Android classes, so it can be tested on a PC. */
public final class Core {
    private Core() {}

    public interface Progress {
        /** Return false to cancel. */
        boolean at(long done, long total);
    }

    public static final class Cancelled extends IOException {
        public Cancelled() { super("Cancelled"); }
    }

    public static final class Game {
        public File dir;
        public String exe;
        public String unity = "unknown";
        public String backend = "unknown";
    }

    public static final class Settings {
        public String driver = "turnip27.0.0"; // "" keeps the container's own driver
        public String resolution = "1280x720";
        public int fps = 30;
        public String preset = "INTERMEDIATE";
        public String dxvk = "2.3.1";
        public boolean bigCores = true;
        public boolean fastMemory = false;
        public boolean forceVulkan = false;
        public boolean hud = true;
        public boolean sharpen = false;
        public boolean frameGen = false;
        public boolean lowLatency = false;
        public boolean steady = false; // hand over pictures in step with the screen
        public boolean sound = true;
        public boolean otherDecoder = false; // for videos inside the game
        public String extraArgs = "";
    }

    // ---- finding the game -------------------------------------------------

    /** Finds a Unity game: an .exe next to a matching "<name>_Data" folder. */
    public static Game findGame(File root) {
        ArrayDeque<File> queue = new ArrayDeque<File>();
        ArrayDeque<Integer> depths = new ArrayDeque<Integer>();
        queue.add(root);
        depths.add(0);
        while (!queue.isEmpty()) {
            File dir = queue.remove();
            int depth = depths.remove();
            File[] files = dir.listFiles();
            if (files == null) continue;
            java.util.Arrays.sort(files);
            for (File f : files) {
                String n = f.getName();
                if (!f.isFile() || !n.toLowerCase(Locale.ROOT).endsWith(".exe")) continue;
                File data = new File(dir, n.substring(0, n.length() - 4) + "_Data");
                if (!data.isDirectory()) continue;
                Game g = new Game();
                g.dir = dir;
                g.exe = n;
                if (new File(dir, "GameAssembly.dll").isFile()) g.backend = "IL2CPP";
                else if (new File(data, "Managed").isDirectory()) g.backend = "Mono";
                g.unity = unityVersion(data);
                return g;
            }
            if (depth < 4) for (File f : files) if (f.isDirectory()) {
                queue.add(f);
                depths.add(depth + 1);
            }
        }
        return null;
    }

    private static final Pattern UNITY = Pattern.compile("(20\\d\\d|[5-9]\\d{0,3})\\.\\d+\\.\\d+[abfp]\\d+");

    static String unityVersion(File data) {
        for (String name : new String[]{"globalgamemanagers", "data.unity3d", "level0"}) {
            File f = new File(data, name);
            if (!f.isFile()) continue;
            byte[] b = new byte[4096];
            InputStream in = null;
            try {
                in = new FileInputStream(f);
                int n = Math.max(0, in.read(b));
                Matcher m = UNITY.matcher(new String(b, 0, n, "ISO-8859-1"));
                if (m.find()) return m.group();
            } catch (IOException ignored) {
            } finally { close(in); }
        }
        return "unknown";
    }

    /** "alpha", "prologue", or "" when the name doesn't say. */
    public static String kindOf(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.contains("alpha")) return "alpha";
        if (n.contains("prologue")) return "prologue";
        return "";
    }

    /** Which build a zip holds, read from the exe name first and the zip name second. */
    public static String kindOfZip(File zip) throws IOException {
        ZipFile z = new ZipFile(zip);
        try {
            boolean anyExe = false;
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                String n = en.nextElement().getName().replace('\\', '/');
                if (!n.toLowerCase(Locale.ROOT).endsWith(".exe")) continue;
                anyExe = true;
                String k = kindOf(n.substring(n.lastIndexOf('/') + 1));
                if (!k.isEmpty()) return k;
            }
            if (!anyExe) throw new IOException("There's no Windows .exe in this zip, so it isn't a PC build of the game.");
        } finally { z.close(); }
        return kindOf(zip.getName());
    }

    // ---- importing --------------------------------------------------------

    public static long unpackedSize(File zip) throws IOException {
        ZipFile z = new ZipFile(zip);
        long total = 0;
        try {
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) total += Math.max(0, en.nextElement().getSize());
        } finally { z.close(); }
        return total;
    }

    public static void unzip(File zip, File dest, long total, Progress p) throws IOException {
        if (!dest.isDirectory() && !dest.mkdirs()) throw new IOException("Couldn't create " + dest);
        String safe = dest.getCanonicalPath() + File.separator;
        ZipFile z = new ZipFile(zip);
        try {
            byte[] buf = new byte[1 << 17];
            long done = 0;
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                String name = e.getName().replace('\\', '/');
                File out = new File(dest, name).getCanonicalFile();
                if (!(out.getPath() + File.separator).startsWith(safe)) throw new IOException("This zip contains an unsafe path: " + name);
                if (name.endsWith("/")) { out.mkdirs(); continue; }
                File parent = out.getParentFile();
                if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Couldn't create " + parent);
                InputStream in = null;
                OutputStream os = null;
                try {
                    in = z.getInputStream(e);
                    os = new FileOutputStream(out);
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        os.write(buf, 0, n);
                        done += n;
                        if (!p.at(done, total)) throw new Cancelled();
                    }
                } finally { close(os); close(in); }
            }
        } finally { z.close(); }
    }

    /**
     * Unpacks into a temporary folder, checks it really is a game, then swaps it into place.
     * The previous copy is only removed after the new one is ready.
     */
    public static Game install(File zip, File target, Progress p) throws IOException {
        File tmp = new File(target.getParentFile(), "." + target.getName() + ".new");
        File old = new File(target.getParentFile(), "." + target.getName() + ".old");
        delete(tmp);
        try {
            unzip(zip, tmp, unpackedSize(zip), p);
            Game g = findGame(tmp);
            if (g == null) throw new IOException("No Unity game was found in this zip. Pick the Windows build of Night-Runners.");
            if (!target.exists() && old.exists() && !old.renameTo(target)) throw new IOException("Couldn't restore the previous copy.");
            delete(old);
            if (target.exists() && !target.renameTo(old)) throw new IOException("Couldn't replace the current copy.");
            if (!g.dir.renameTo(target)) {
                old.renameTo(target);
                throw new IOException("Couldn't move the game into place.");
            }
            delete(old);
            return findGame(target);
        } finally { delete(tmp); }
    }

    public static void delete(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) delete(k);
        f.delete();
    }

    private static void close(java.io.Closeable c) {
        try { if (c != null) c.close(); } catch (IOException ignored) {}
    }

    // ---- launching --------------------------------------------------------

    private static final String THREADS = "gfx-enable-gfx-jobs=";

    /** Turns Unity's threaded rendering on or off in boot.config. The game's own file is kept and put back. */
    public static void setThreads(File exe, boolean on) throws IOException {
        String n = exe.getName();
        File data = new File(exe.getParentFile(), n.substring(0, n.length() - 4) + "_Data");
        File boot = new File(data, "boot.config"), saved = new File(data, "boot.config.thorgarage");
        if (!on) {
            if (saved.isFile()) { write(boot, read(saved)); saved.delete(); }
            return;
        }
        if (saved.isFile() || !boot.isFile()) return;
        String text = read(boot);
        write(saved, text);
        StringBuilder b = new StringBuilder();
        for (String line : text.split("\r?\n")) if (!line.isEmpty() && !line.startsWith(THREADS)) b.append(line).append('\n');
        write(boot, b.append(THREADS).append("1\n").toString());
    }

    static final String ASIDE = ".runners-aside";
    private static final Pattern VIDEO = Pattern.compile("(?i).+\\.(mp4|m4v|webm|mov|avi|wmv|ogv|mpe?g)");

    private static File streaming(File exe) {
        String n = exe.getName();
        return new File(exe.getParentFile(), n.substring(0, Math.max(0, n.length() - 4)) + "_Data/StreamingAssets");
    }

    /** How many loose videos the game has, counting the ones that were set aside. */
    static int videos(File exe) { return videos(streaming(exe), 0, null); }

    /**
     * Sets the game's loose videos aside, or puts them back. Nothing is deleted. The new name itself says that a file was set
     * aside, so they can be put back whatever happens in between. Returns how many are still aside.
     */
    static int setVideos(File exe, boolean aside) { videos(streaming(exe), 0, aside); return aside ? videos(exe) : left(streaming(exe), 0); }

    private static int videos(File dir, int depth, Boolean aside) {
        File[] in = depth > 6 ? null : dir.listFiles();
        int n = 0;
        if (in != null) for (File f : in) {
            if (f.isDirectory()) { n += videos(f, depth + 1, aside); continue; }
            String name = f.getName();
            boolean is = name.endsWith(ASIDE);
            String real = is ? name.substring(0, name.length() - ASIDE.length()) : name;
            if (!VIDEO.matcher(real).matches()) continue;
            n++;
            if (aside == null || aside == is) continue;
            File to = new File(dir, aside ? name + ASIDE : real);
            if (!to.exists()) f.renameTo(to); // never over a file that is already there
        }
        return n;
    }

    private static int left(File dir, int depth) {
        File[] in = depth > 6 ? null : dir.listFiles();
        int n = 0;
        if (in != null) for (File f : in) n += f.isDirectory() ? left(f, depth + 1) : f.getName().endsWith(ASIDE) && !new File(dir, f.getName().substring(0, f.getName().length() - ASIDE.length())).exists() ? 1 : 0;
        return n;
    }

    static String read(File f) throws IOException {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        InputStream in = new FileInputStream(f);
        try { byte[] b = new byte[8192]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); } finally { in.close(); }
        return o.toString("UTF-8");
    }

    static void write(File f, String s) throws IOException {
        OutputStream o = new FileOutputStream(f);
        try { o.write(s.getBytes("UTF-8")); } finally { o.close(); }
    }

    /** Winlator splits its command on these, so a folder containing them wouldn't start. */
    public static boolean pathIsLaunchable(String path) {
        return path.matches("\\p{ASCII}*") && !path.contains("wine ") && !Pattern.compile("[\"'`$&;|<>()\\\\=\\r\\n]").matcher(path).find();
    }

    public static String cleanDriver(String s) { return s.replaceAll("[;=\\r\\n]", "").trim(); }

    public static String unityArgs(Settings s) {
        String[] wh = s.resolution.split("x");
        String a = "-screen-width " + wh[0] + " -screen-height " + wh[1];
        String extra = s.extraArgs.replaceAll("[\\r\\n]", " ").trim();
        if (!extra.contains("-screen-fullscreen")) a += " -screen-fullscreen 1";
        if (s.forceVulkan) a += " -force-vulkan";
        return extra.isEmpty() ? a : a + " " + extra;
    }

    /** The shortcut file Winlator reads. Settings left out fall back to the container's own. */
    public static String shortcut(String name, File exe, int container, Settings s, String bigCoreList) {
        StringBuilder b = new StringBuilder();
        b.append("[Desktop Entry]\n");
        b.append("Name=").append(name).append('\n');
        b.append("Exec=env WINEPREFIX=\"/home/xuser/.wine\" wine \"").append(exe.getAbsolutePath()).append("\"\n");
        b.append("Type=Application\n");
        b.append("container_id:").append(container).append('\n');
        b.append("\n[Extra Data]\n");
        b.append("execArgs=").append(unityArgs(s)).append('\n');
        b.append("screenSize=").append(s.resolution).append('\n');
        boolean basic = s.dxvk.equals("wined3d"); // Windows' own drawing, over the engine's OpenGL driver. The only path that doesn't need Vulkan
        if (!s.driver.isEmpty()) {
            b.append("graphicsDriver=").append(basic ? "freedreno" : "wrapper").append('\n');
            b.append("graphicsDriverConfig=vulkanVersion=1.3;version=").append(cleanDriver(s.driver))
             .append(";blacklistedExtensions=;maxDeviceMemory=0;presentMode=").append(s.steady ? "fifo" : "mailbox").append(";syncFrame=0;disablePresentWait=0")
             .append(";resourceType=auto;bcnEmulation=auto;bcnEmulationType=compute;bcnEmulationCache=0;gpuName=Device\n");
        }
        b.append("dxwrapper=").append(basic ? "wined3d" : "dxvk+vkd3d").append('\n');
        b.append("dxwrapperConfig=version=").append(basic ? "1.10.3" : s.dxvk).append(",framerate=").append(s.fps)
         .append(",maxFrameLatency=").append(s.lowLatency ? "1" : "0")
         .append(",async=0,asyncCache=0,vkd3dVersion=None,vkd3dLevel=12_1,ddrawrapper=none,csmt=3")
         .append(",gpuName=NVIDIA GeForce GTX 480,videoMemorySize=2048,strict_shader_math=1")
         .append(",OffscreenRenderingMode=fbo,renderer=gl\n");
        // Extreme only exists for FEXCore; Box64 containers get their own fastest preset.
        b.append("box64Preset=").append(s.preset.equals("EXTREME") ? "PERFORMANCE" : s.preset).append('\n');
        b.append("fexcorePreset=").append(s.preset).append('\n');
        b.append("envVars=TU_DEBUG=").append(s.fastMemory ? "noconform" : "noconform,sysmem")
         .append(s.sound ? "" : " WINEDLLOVERRIDES=mmdevapi=d").append('\n'); // without this library the game finds no speakers and carries on
        if (s.otherDecoder) b.append("builtinDecoder=ffmpeg\n");
        if (s.bigCores && !bigCoreList.isEmpty()) {
            b.append("cpuList=").append(bigCoreList).append('\n');
            b.append("syncCpuTopology=1\n");
        }
        b.append("sharpnessEffect=").append(s.sharpen ? "CAS" : "None").append('\n');
        if (s.sharpen) b.append("sharpnessLevel=70\nsharpnessDenoise=0\n");
        b.append("frameGen=").append(s.frameGen ? "1" : "0").append('\n');
        // Frame generation only runs in Winlator's Vulkan renderer.
        if (s.frameGen) b.append("frameGenEngine=wfg\nframeGenMultiplier=2\nframeGenTargetRate=-1\nframeGenFlowScale=50\nrendererNative=0\nuseDisplayX=0\n");
        b.append("hudMode=").append(s.hud ? "2" : "0").append('\n');
        return b.toString();
    }
}
