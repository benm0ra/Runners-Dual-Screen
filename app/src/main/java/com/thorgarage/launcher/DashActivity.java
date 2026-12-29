package com.thorgarage.launcher;

import android.os.Bundle;

/** The phone on the Thor's other screen, both in the menus and while a game runs. */
public class DashActivity extends Screen {
    @Override String hash() { return "#dash"; }

    @Override protected void onCreate(Bundle state) {
        dash = this;
        // Touches still work, but the controller and keys stay with the game or launcher on the other screen.
        keysPassBy(true);
        super.onCreate(state);
    }

    @Override protected void onResume() {
        super.onResume();
        giveControlsBack(this);
    }

    /** The keyboard needs focus, so borrow it only while typing a memo. */
    @Override void typing(boolean on) {
        keysPassBy(!on);
        if (!on) giveControlsBack(this);
    }

    @Override protected void onDestroy() {
        if (dash == this) dash = null;
        super.onDestroy();
    }
}
