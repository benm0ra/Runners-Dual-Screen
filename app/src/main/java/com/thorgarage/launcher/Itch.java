package com.thorgarage.launcher;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds and downloads the player's own copy of a build with their itch.io API key. */
public final class Itch {
    public static final class Upload {
        public String id, name, date, keyId = "";
        /** Set for a plain public file, which needs no key. */
        String url;
        public long size;
        /** Changes whenever the developer uploads something new. */
        public String signature() { return id + "/" + date + "/" + size; }
    }

    private final String api, key;
    private final boolean checkHttps;

    public Itch(String key) { this("https://api.itch.io", key, true); }
    Itch(String api, String key, boolean checkHttps) { this.api = api; this.key = key; this.checkHttps = checkHttps; }

    public static boolean looksLikeKey(String s) { return s.matches("[A-Za-z0-9]{20,128}"); }
    static String page(String kind) { return "https://planet-jem.itch.io/night-runners-" + (kind.equals("alpha") ? "private-alpha" : "prologue"); }

    private static HttpURLConnection connect(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("User-Agent", "RunnersDualScreen/0.5");
        return c;
    }

    private static String text(InputStream in) throws IOException {
        if (in == null) return "";
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > 8 << 20) throw new IOException("itch.io sent too much data."); }
            return o.toString("UTF-8");
        } finally { in.close(); }
    }

    /** Reads a public page, following redirects. No key is sent. */
    static String publicPage(String url) throws IOException {
        for (int hop = 0; hop < 4; hop++) {
            HttpURLConnection c = connect(url);
            try {
                int code = c.getResponseCode();
                if (code >= 301 && code <= 308) { url = new URL(new URL(url), c.getHeaderField("Location")).toString(); continue; }
                if (code != 200) throw new IOException(new URL(url).getHost() + " answered " + code + ". Try again later.");
                return text(c.getInputStream());
            } finally { c.disconnect(); }
        }
        throw new IOException("Too many redirects.");
    }

    private JSONObject get(String path) throws IOException {
        HttpURLConnection c = connect(api + path);
        c.setRequestProperty("Authorization", "Bearer " + key);
        try {
            int code = c.getResponseCode();
            if (code == 401) throw new IOException("itch.io didn't accept the key. Connect again with a new one.");
            if (code == 403 || code == 404) throw new NoAccess();
            if (code != 200) throw new IOException("itch.io had a problem (" + code + "). Try again later.");
            JSONObject o = new JSONObject(text(c.getInputStream()));
            if (o.has("errors")) {
                String e = o.get("errors").toString();
                throw new IOException(e.contains("key") ? "itch.io didn't accept the key. Connect again with a new one." : "itch.io said: " + e);
            }
            return o;
        } catch (JSONException e) { throw new IOException("itch.io sent an answer this app doesn't understand."); }
        finally { c.disconnect(); }
    }

    public static final class NoAccess extends IOException {
        NoAccess() { super("Your itch.io account doesn't have this build. For the Private Alpha, link your Patreon on its itch.io page first."); }
        NoAccess(String why) { super(why); }
    }

    public String username() throws IOException {
        JSONObject u = get("/profile").optJSONObject("user");
        if (u == null) throw new IOException("itch.io didn't say who this key belongs to.");
        return u.optString("username", "your account");
    }

    /** The newest Windows zip of this build that the account can download. */
    public Upload latest(String kind) throws IOException {
        String game = "", keyId = "", want = page(kind);
        for (int p = 1; p <= 100 && game.isEmpty(); p++) {
            JSONArray rows = get("/profile/owned-keys?page=" + p).optJSONArray("owned_keys");
            if (rows == null || rows.length() == 0) break; // an empty list arrives as {}
            for (int i = 0; i < rows.length(); i++) {
                JSONObject g = rows.optJSONObject(i) == null ? null : rows.optJSONObject(i).optJSONObject("game");
                if (g == null || !want.equalsIgnoreCase(g.optString("url"))) continue;
                game = String.valueOf(g.optLong("id"));
                keyId = String.valueOf(rows.optJSONObject(i).optLong("id"));
                break;
            }
        }
        // Access through Patreon may not show up as an owned key, so ask about the game itself.
        if (game.isEmpty()) game = gameId(want);
        JSONArray files = get("/games/" + game + "/uploads" + query(keyId)).optJSONArray("uploads");
        Upload best = null;
        boolean other = false;
        if (files != null) for (int i = 0; i < files.length(); i++) {
            JSONObject f = files.optJSONObject(i);
            if (f == null) continue;
            String name = f.optString("filename"), traits = String.valueOf(f.opt("traits")) + f.opt("platforms");
            if (!traits.contains("windows") && (traits.contains("linux") || traits.contains("osx") || traits.contains("android"))) continue;
            if (!name.toLowerCase(Locale.ROOT).endsWith(".zip")) { other = true; continue; }
            Upload u = new Upload();
            u.id = String.valueOf(f.optLong("id"));
            u.name = name;
            u.size = f.optLong("size");
            u.date = f.optString("updated_at", f.optString("created_at"));
            u.keyId = keyId;
            if (best == null || u.date.compareTo(best.date) > 0) best = u;
        }
        if (best == null) {
            if (other) throw new NoAccess("This build isn't a .zip on itch.io. Download and extract it yourself, then import the folder.");
            throw new NoAccess();
        }
        return best;
    }

    private static String query(String keyId) { return keyId.isEmpty() ? "" : "?download_key_id=" + keyId; }

    String gameId(String url) throws IOException {
        HttpURLConnection c = connect(url);
        try {
            if (c.getResponseCode() == 200) {
                Matcher m = Pattern.compile("games/(\\d+)\"").matcher(text(c.getInputStream()));
                if (m.find()) return m.group(1);
            }
        } finally { c.disconnect(); }
        throw new NoAccess();
    }

    static File part(Upload u, File dest) { return new File(dest.getPath() + "." + Integer.toHexString(u.signature().hashCode()) + ".part"); }

    /** Downloads to dest. A stopped or dropped download carries on from where it was. */
    public void download(Upload u, File dest, Core.Progress p) throws IOException {
        if (u.size > 0 && dest.length() == u.size) return; // finished last time, but unpacking was stopped
        File part = part(u, dest);
        int failures = 0;
        while (true) {
            long before = part.length();
            try {
                if (u.size <= 0 || before < u.size) fetch(u, part, p);
                if (u.size > 0 && part.length() != u.size) {
                    if (part.length() > u.size) part.delete();
                    throw new IOException("The download came through incomplete.");
                }
                dest.delete();
                if (!part.renameTo(dest)) throw new IOException("Couldn't save the download.");
                return;
            } catch (Core.Cancelled e) { throw e; }
            catch (NoAccess e) { throw e; }
            catch (IOException e) {
                failures = part.length() > before ? 0 : failures + 1;
                if (failures >= 20) throw new IOException("The download stopped: " + e.getMessage() + " Try again and it carries on from here.");
                if (!p.at(part.length(), u.size)) throw new Core.Cancelled();
                try { for (long wait = checkHttps ? Math.min(30000L, 2000L * (failures + 1)) : 10; wait > 0; wait -= 500) { Thread.sleep(Math.min(500, wait)); if (!p.at(part.length(), u.size)) throw new Core.Cancelled(); } } catch (InterruptedException x) { throw new Core.Cancelled(); }
            }
        }
    }

    private void fetch(Upload u, File part, Core.Progress p) throws IOException {
        String url = u.url != null ? u.url : api + "/uploads/" + u.id + "/download" + query(u.keyId), site = u.url != null ? "GitHub" : "itch.io";
        for (int hop = 0; hop < 6; hop++) {
            if (checkHttps && !url.startsWith("https://")) throw new IOException(site + " pointed to an unsafe address.");
            long have = part.length();
            HttpURLConnection c = connect(url);
            // The key only ever goes to itch.io, not to the file server it redirects to.
            if (u.url == null && url.startsWith(api + "/")) c.setRequestProperty("Authorization", "Bearer " + key);
            c.setRequestProperty("Accept-Encoding", "identity");
            if (have > 0) c.setRequestProperty("Range", "bytes=" + have + "-");
            try {
                int code = c.getResponseCode();
                if (code >= 301 && code <= 308) { url = new URL(new URL(url), c.getHeaderField("Location")).toString(); continue; }
                if (u.url == null && (code == 401 || code == 403)) throw new NoAccess();
                if (code == 416) { part.delete(); throw new IOException("The file changed."); }
                if (code != 200 && code != 206) throw new IOException("The server answered " + code + ".");
                boolean resume = code == 206;
                long done = resume ? have : 0;
                InputStream in = c.getInputStream();
                FileOutputStream out = new FileOutputStream(part, resume);
                try {
                    byte[] b = new byte[1 << 16];
                    int n;
                    while ((n = in.read(b)) > 0) {
                        out.write(b, 0, n);
                        done += n;
                        if (!p.at(done, u.size)) throw new Core.Cancelled();
                    }
                } finally { out.close(); in.close(); }
                return;
            } finally { c.disconnect(); }
        }
        throw new IOException(site + " redirected too many times.");
    }
}
