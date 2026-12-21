package com.minidroid.desk;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;

/**
 * On low-resolution phones the desktop is a tall screen turned on its side (see Select-DesktopSize in
 * miniDroid.ps1). The desktop and an invisible window of the dock ask Android for that, instead of changing the
 * phone's rotation setting, so there is nothing to put back when the app stops or the cable comes out.
 * Both are needed: Android hides the dock's windows in Settings, and other apps cover the desktop.
 */
final class Sideways {
    private static final String KEY = "sideways";

    /** Remembers what miniDroid.ps1 asked for, as Android may restart the app during a session. */
    static void read(Context c, Intent i) {
        if (i != null && i.hasExtra(KEY)) prefs(c).edit().putBoolean(KEY, i.getBooleanExtra(KEY, false)).apply();
    }

    static boolean wanted(Context c) { return prefs(c).getBoolean(KEY, false); }

    static void hold(Activity a) {
        a.setRequestedOrientation(wanted(a) ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("desktop", Context.MODE_PRIVATE); }

    private Sideways() {}
}