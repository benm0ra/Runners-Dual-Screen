package com.thorgarage.launcher;

import android.os.Bundle;

/** The phone on the Thor's other screen, both in the menus and while a game runs. */
public class DashActivity extends Screen {
    @Override String hash() { return "#dash"; }

    @Override protected void onCreate(Bundle state) {
        dash = this;
        // During a game, touches still work here but the controller and keys stay with the game.
        keysPassBy(playing);
        super.onCreate(state);
    }

    /** Also after a browser that covered the phone closes. */
    @Override protected void onResume() {
        super.onResume();
        giveControlsBack(300);
    }

    /** The keyboard needs focus, so borrow it only while typing a memo. */
    @Override void typing(boolean on) {
        keysPassBy(!on && playing);
        if (!on) giveControlsBack(100); else if (playing) takeControls();
    }

    @Override protected void onDestroy() {
        if (dash == this) dash = null;
        if (!playing && live != null && !live.isFinishing()) live.giveControlsBack(0);
        super.onDestroy();
    }
}
