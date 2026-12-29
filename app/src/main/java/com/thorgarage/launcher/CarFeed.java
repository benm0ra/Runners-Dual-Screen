package com.thorgarage.launcher;

import org.json.JSONObject;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;

/**
 * Receives car data from a mod inside the game. Only this device can send to it.
 * One UDP packet to 127.0.0.1:47800 per update, up to 30 a second:
 * {"speed":142.4,"rpm":6100,"maxRpm":8000,"gear":4}   speed in km/h, gear -1 is reverse and 0 is neutral
 */
final class CarFeed {
    static final int PORT = 47800;
    private static boolean running;
    private CarFeed() {}

    static synchronized void start() {
        if (running) return;
        running = true;
        Thread t = new Thread(new Runnable() { public void run() { listen(); } }, "car-feed");
        t.setDaemon(true);
        t.start();
    }

    private static double number(JSONObject o, String k, double low, double high) {
        double v = o.optDouble(k, 0);
        return Double.isNaN(v) ? low : Math.max(low, Math.min(high, v));
    }

    private static void listen() {
        DatagramSocket socket = null;
        try {
            socket = new DatagramSocket(PORT, InetAddress.getByName("127.0.0.1"));
            byte[] buf = new byte[1024];
            long last = 0;
            while (true) {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                socket.receive(p);
                long now = System.currentTimeMillis();
                if (now - last < 30) continue;
                last = now;
                try {
                    JSONObject in = new JSONObject(new String(buf, 0, p.getLength(), "UTF-8"));
                    final JSONObject car = new JSONObject().put("speed", number(in, "speed", 0, 999)).put("rpm", number(in, "rpm", 0, 20000))
                        .put("maxRpm", number(in, "maxRpm", 1000, 20000)).put("gear", (int) number(in, "gear", -1, 12));
                    Screen.UI.post(new Runnable() { public void run() {
                        Screen s = Screen.dash != null ? Screen.dash : Screen.live;
                        if (s != null) s.send("car", car);
                    } });
                } catch (Exception badPacket) { /* skip it and wait for the next one */ }
            }
        } catch (Exception e) {
            android.util.Log.w("ThorGarage", "Car feed stopped", e);
        } finally {
            if (socket != null) socket.close();
            synchronized (CarFeed.class) { running = false; }
        }
    }
}
