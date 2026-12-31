package com.thorgarage.launcher;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.SoundPool;

import java.util.HashMap;
import java.util.Map;

/** The short sounds of the menus. res/raw/sfx_*.ogg and the music, menu.ogg, were made with ElevenLabs. */
final class Sounds {
    private static final String[] NAMES = {"move", "pick", "back", "shift", "beep", "launch"};
    private static final long TAIL = 2500; // the longest one is over by then
    private static Map<String, Integer> ids;
    private static SoundPool pool;
    private static long last;
    private static boolean others;

    private Sounds() {}

    /** Loading takes a moment, so do it before the first one is needed. */
    static synchronized void load(Context c) {
        if (pool != null) return;
        pool = new SoundPool.Builder().setMaxStreams(4).setAudioAttributes(new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        ids = new HashMap<>();
        for (String n : NAMES) {
            int res = c.getResources().getIdentifier("sfx_" + n, "raw", c.getPackageName());
            if (res != 0) ids.put(n, pool.load(c, res, 1));
        }
    }

    static synchronized void play(Context c, String name) {
        load(c);
        Integer id = ids.get(name);
        if (id == null) return;
        others = othersPlaying(c); // asked before our own sound can count as music
        last = System.currentTimeMillis();
        pool.play(id, .5f, .5f, 1, 0, 1);
    }

    /** Whether another app plays music. Android counts our own sounds too, so right after one the earlier answer is used. */
    static synchronized boolean othersPlaying(Context c) {
        if (System.currentTimeMillis() - last < TAIL) return others;
        return ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).isMusicActive();
    }
}
