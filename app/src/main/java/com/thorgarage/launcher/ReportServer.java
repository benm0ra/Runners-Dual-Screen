package com.thorgarage.launcher;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;

/** Shows the report as a web page to a computer on the same Wi-Fi, because getting text off a handheld is a chore. Only while the person has it open. */
final class ReportServer {
    private static final int PORT = 8000;
    private static final long OPEN = 15 * 60_000;
    private static ServerSocket socket;

    private ReportServer() {}

    /** Returns the address to open. The code at the end keeps others on the network from stumbling on it. */
    static synchronized String start(String report) throws IOException {
        stop();
        String ip = address();
        if (ip == null) throw new IOException("Connect the Thor to Wi-Fi first.");
        String code = String.valueOf(1000 + new java.security.SecureRandom().nextInt(9000));
        ServerSocket s = new ServerSocket();
        s.setReuseAddress(true);
        try { s.bind(new InetSocketAddress(ip, PORT)); }
        catch (IOException e) { s.close(); s = new ServerSocket(); s.bind(new InetSocketAddress(ip, 0)); } // the port is taken
        socket = s;
        final ServerSocket mine = s;
        final byte[] page = page(report);
        Thread t = new Thread(() -> serve(mine, "/" + code, page, System.currentTimeMillis() + OPEN), "Runners-report");
        t.setDaemon(true);
        t.start();
        return "http://" + ip + ":" + s.getLocalPort() + "/" + code;
    }

    static synchronized void stop() {
        if (socket != null) try { socket.close(); } catch (IOException ignored) {}
        socket = null;
    }

    private static void serve(ServerSocket s, String path, byte[] page, long until) {
        try {
            while (System.currentTimeMillis() < until) {
                s.setSoTimeout((int) Math.max(1, until - System.currentTimeMillis()));
                try (Socket c = s.accept()) {
                    c.setSoTimeout(5000);
                    BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.ISO_8859_1));
                    String first = in.readLine();
                    for (int i = 0; i < 100; i++) { String l = in.readLine(); if (l == null || l.isEmpty()) break; }
                    boolean ok = first != null && (first.startsWith("GET " + path + " ") || first.startsWith("GET " + path + "/ "));
                    byte[] body = ok ? page : "Check the address. It ends in the four digits shown on the Thor.".getBytes(StandardCharsets.UTF_8);
                    OutputStream out = c.getOutputStream();
                    out.write(("HTTP/1.1 " + (ok ? "200 OK" : "404 Not Found") + "\r\nContent-Type: text/" + (ok ? "html" : "plain") + "; charset=utf-8\r\nContent-Length: " + body.length + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
                    out.write(body);
                    out.flush();
                } catch (SocketTimeoutException e) { // nobody came, or one visitor said nothing
                } catch (IOException e) { if (s.isClosed()) return; }
            }
            s.close();
        } catch (IOException ignored) {}
    }

    static byte[] page(String report) {
        String safe = report.replace("&", "&amp;").replace("<", "&lt;").replace("\0", "");
        return ("<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width'><title>Runners report</title>"
            + "<style>body{font:16px sans-serif;margin:24px;background:#101412;color:#f4f7f0}button,a{font:700 18px sans-serif;padding:12px 20px;margin:0 10px 16px 0;background:#e21b1b;color:#fff;border:0;text-decoration:none;display:inline-block;cursor:pointer}textarea{width:100%;height:70vh;box-sizing:border-box;background:#000;color:#cfe3d3;font:13px monospace}</style>"
            + "<h1>Runners report</h1><button onclick=\"t.select();document.execCommand('copy');this.textContent='Copied'\">Copy it all</button>"
            + "<a id=d download='Runners report.txt'>Save as a file</a><textarea id=t readonly>\n" + safe + "</textarea>"
            + "<script>d.href=URL.createObjectURL(new Blob([t.value],{type:'text/plain'}))</script>").getBytes(StandardCharsets.UTF_8);
    }

    /** The Thor's own address on the local network. */
    private static String address() throws IOException {
        String any = null;
        for (Enumeration<NetworkInterface> all = NetworkInterface.getNetworkInterfaces(); all != null && all.hasMoreElements(); ) {
            NetworkInterface n = all.nextElement();
            if (!n.isUp() || n.isLoopback() || n.isPointToPoint()) continue;
            for (Enumeration<InetAddress> in = n.getInetAddresses(); in.hasMoreElements(); ) {
                InetAddress a = in.nextElement();
                if (!(a instanceof Inet4Address) || !a.isSiteLocalAddress()) continue;
                if (n.getName().startsWith("wlan") || n.getName().startsWith("eth")) return a.getHostAddress();
                any = a.getHostAddress();
            }
        }
        return any;
    }
}
