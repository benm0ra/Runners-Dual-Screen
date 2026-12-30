package com.thorgarage.launcher;

import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Bundle;

/** The launcher itself. */
public class MainActivity extends Screen {
    private MediaPlayer player;
    volatile boolean visible;

    @Override String hash() { return ""; }

    @Override void music(boolean on) {
        if (!on || !visible) { if (player != null && player.isPlaying()) player.pause(); return; }
        if (player != null && player.isPlaying()) return;
        if (((AudioManager) getSystemService(AUDIO_SERVICE)).isMusicActive()) return; // don't play over the user's own music
        if (player == null) {
            java.io.File track = track();
            int bundled = getResources().getIdentifier("menu", "raw", getPackageName());
            player = track.isFile() ? MediaPlayer.create(this, android.net.Uri.fromFile(track)) : bundled == 0 ? null : MediaPlayer.create(this, bundled);
            if (player == null) return; // no track, or Android can't play it
            player.setLooping(true);
            player.setVolume(.35f, .35f);
        }
        player.start();
    }

    @Override void trackChanged() {
        if (player != null) { player.release(); player = null; }
    }

    @Override protected void onPause() {
        visible = false;
        music(false);
        super.onPause();
    }

    @Override protected void onCreate(Bundle state) {
        live = this;
        if (state == null) phoneClosed = false;
        super.onCreate(state);
        keepAwake();
        SaveBridge.start(getApplicationContext());
    }

    @Override protected void onResume() {
        visible = true;
        installing = false;
        super.onResume();
        if (playing && here() != gameDisplay && gameTask() != null) { // still beside a running game, for example after sleep
            keysPassBy(!editing);
            if (!editing) giveControlsBack(100);
            return;
        }
        playing = false;
        keysPassBy(false);
        if (dash != null) dash.keysPassBy(false);
    }

    /** Beside a running game, take the keys only while typing. */
    @Override void typing(boolean on) {
        if (playing) keysPassBy(!on);
        if (on) takeControls(); else if (playing) giveControlsBack(0);
    }

    @Override protected void onStop() {
        // Leaving the launcher without starting a game puts the phone away too.
        if (!playing && !isChangingConfigurations() && dash != null) dash.finish();
        super.onStop();
        final android.content.Context c = getApplicationContext();
        new Thread(new Runnable() { public void run() { SaveBridge.keep(c); } }).start(); // tunes and notes that changed
    }

    @Override protected void onDestroy() {
        if (player != null) { player.release(); player = null; }
        if (live == this) live = null;
        super.onDestroy();
    }
}
