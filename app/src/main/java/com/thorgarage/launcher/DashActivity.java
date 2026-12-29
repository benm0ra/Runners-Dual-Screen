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
        giveControlsBack(600);
    }

    /** The keyboard needs focus, so borrow it only while typing a memo. */
    @Override void typing(boolean on) {
        keysPassBy(!on && playing);
        if (!on) giveControlsBack(100);
    }

    @Override protected void onDestroy() {
        if (dash == this) dash = null;
        super.onDestroy();
    }
}
