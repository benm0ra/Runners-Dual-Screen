package com.thorgarage.launcher;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds newer versions of this app on its GitHub Releases page and downloads them. */
final class Updates {
    static final String API = "https://api.github.com/repos/benm0ra/runners-dual-screen/releases?per_page=20";
    private static final String FILES = "https://github.com/benm0ra/runners-dual-screen/releases/download/", APK = "Runners-Dual-Screen.apk";
    private static final Pattern VERSION = Pattern.compile("v?(\\d{1,4}(?:\\.\\d{1,4}){0,3})(?:-(alpha|beta|rc)(?:\\.?(\\d{1,4}))?)?");
    private Updates() {}

    /** Below 0 when a is older than b. Alpha comes before beta, then rc, then the finished version. */
    static int compare(String a, String b) {
        int[] x = parts(a), y = parts(b);
        for (int i = 0; i < x.length; i++) if (x[i] != y[i]) return x[i] < y[i] ? -1 : 1;
        return 0;
    }

    private static int[] parts(String v) {
        int[] out = new int[6];
        Matcher m = VERSION.matcher(v);
        if (!m.matches()) return out; // unreadable counts as the oldest
        String[] n = m.group(1).split("\\.");
        for (int i = 0; i < n.length; i++) out[i] = Integer.parseInt(n[i]);
        out[4] = m.group(2) == null ? 4 : m.group(2).equals("alpha") ? 1 : m.group(2).equals("beta") ? 2 : 3;
        out[5] = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
        return out;
    }

    /** The newest release that's newer than this version, or null. Alphas count, since that's all there is for now. */
    static JSONObject newest(String json, String current) throws JSONException {
        JSONArray all = new JSONArray(json);
        JSONObject best = null;
        for (int i = 0; i < all.length(); i++) {
            JSONObject r = all.getJSONObject(i);
            String tag = r.optString("tag_name");
            if (r.optBoolean("draft") || !VERSION.matcher(tag).matches()) continue;
            String version = tag.startsWith("v") ? tag.substring(1) : tag;
            if (compare(version, best == null ? current : best.getString("version")) <= 0) continue;
            JSONArray files = r.optJSONArray("assets");
            for (int k = 0; files != null && k < files.length(); k++) {
                JSONObject f = files.getJSONObject(k);
                String url = f.optString("browser_download_url"), digest = f.optString("digest");
                // Only this project's own file, and only with a fingerprint to check it against.
                if (!APK.equals(f.optString("name")) || !"uploaded".equals(f.optString("state"))) continue;
                if (!url.toLowerCase(Locale.ROOT).startsWith(FILES) || !digest.matches("sha256:[0-9a-f]{64}") || f.optLong("size") <= 0) continue;
                best = new JSONObject().put("version", version).put("url", url).put("size", f.getLong("size")).put("sha256", digest.substring(7)).put("notes", notes(r.optString("body")));
            }
        }
        return best;
    }

    /** What changed, from the "New in" part of the release notes. */
    static String notes(String body) {
        Matcher m = Pattern.compile("(?s)### New in [^\\n]*\\n(.*?)(?=\\n#|\\z)").matcher(body.replace("\r", ""));
        if (!m.find()) return "";
        String t = m.group(1).replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)", "$1").replace("**", "").replace("`", "").replaceAll("(?m)^- ", "").trim();
        return t.length() > 1200 ? t.substring(0, 1200) + "..." : t;
    }

    static File file(File dir, JSONObject u) { return new File(dir, "runners-" + u.optString("version").replaceAll("[^0-9A-Za-z.-]", "") + ".apk"); }

    static void download(JSONObject u, File dest, Core.Progress p, Core.Progress checking) throws IOException {
        Itch.Upload f = new Itch.Upload();
        f.id = "app";
        f.name = f.date = u.optString("sha256");
        f.size = u.optLong("size");
        f.url = u.optString("url");
        new Itch("").download(f, dest, p);
        if (!u.optString("sha256").equals(sha256(dest, checking))) {
            dest.delete();
            throw new IOException("The download doesn't match the one on GitHub, so it was deleted. Try again.");
        }
    }

    static String sha256(File f, Core.Progress p) throws IOException {
        InputStream in = new FileInputStream(f);
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-256");
            byte[] b = new byte[1 << 17];
            long done = 0;
            for (int n; (n = in.read(b)) > 0; ) {
                d.update(b, 0, n);
                if (!p.at(done += n, f.length())) throw new Core.Cancelled();
            }
            StringBuilder s = new StringBuilder();
            for (byte x : d.digest()) s.append(String.format(Locale.ROOT, "%02x", x));
            return s.toString();
        } catch (java.security.NoSuchAlgorithmException e) { throw new IOException(e.getMessage()); }
        finally { in.close(); }
    }
}
