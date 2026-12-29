package com.thorgarage.launcher;

import android.os.Bundle;

/** The phone on the Thor's other screen, both in the menus and while a game runs. */
public class DashActivity extends Screen {
    @Override String hash() { return "#dash"; }

    @Override protected void onCreate(Bundle state) {
        dash = this;
        // Touches still work, but the controller and keys stay with the game or launcher on the other screen.
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        super.onCreate(state);
    }

    /** The keyboard needs focus, so borrow it only while typing a memo. */
    @Override void typing(boolean on) {
        if (on) getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        else getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
    }

    @Override protected void onDestroy() {
        if (dash == this) dash = null;
        super.onDestroy();
    }
}
