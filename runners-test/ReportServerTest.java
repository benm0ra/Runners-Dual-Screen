package com.thorgarage.launcher;

import java.io.*;
import java.net.*;

/** The report page for a computer on the same network. */
public final class ReportServerTest {
    static int n;
    static void ok(boolean c, String m) { if (!c) throw new AssertionError(m); n++; }
    static String get(String u) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection(Proxy.NO_PROXY); c.setConnectTimeout(3000); c.setReadTimeout(3000);
        InputStream in = c.getResponseCode() == 200 ? c.getInputStream() : c.getErrorStream(); ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] x = new byte[8192]; for (int r; (r = in.read(x)) > 0; ) b.write(x, 0, r);
        return c.getResponseCode() + " " + b.toString("UTF-8");
    }
    public static void main(String[] a) throws Exception {
        String page = new String(ReportServer.page("x</textarea><script>bad()</script>\0é"), "UTF-8");
        ok(!page.contains("<script>bad") && page.contains("&lt;/textarea>") && page.contains("é"), "a log can't break the page");
        String u;
        try { u = ReportServer.start("Tune: 540p\nboom"); } catch (IOException e) { System.out.println(n + " report checks passed, no local network here: " + e.getMessage()); return; }
        ok(u.matches("http://[0-9.]+:\\d+/\\d{4}"), u);
        ok(get(u).startsWith("200 ") && get(u).contains("Tune: 540p\nboom"), "the page has the report, as often as you like");
        ok(get(u.replaceAll("\\d{4}$", "12")).startsWith("404 ") && !get(u.replaceAll("\\d{4}$", "")).contains("540p"), "not without the code");
        try (Socket s = new Socket(new URL(u).getHost(), new URL(u).getPort())) { s.getOutputStream().write("\r\n\r\n".getBytes()); s.getOutputStream().flush(); s.getInputStream().read(); }
        ok(get(u).startsWith("200 "), "nonsense doesn't stop it");
        String again = ReportServer.start("second"); ok(get(again).contains("second"), "opening it again shows the new report");
        ReportServer.stop();
        try { get(again); ok(false, "still open"); } catch (ConnectException e) { ok(true, ""); }
        System.out.println(n + " report checks passed");
    }
}
