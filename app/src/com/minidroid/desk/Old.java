package com.minidroid.desk;

import android.content.Context;
import android.os.Build;
import android.provider.Settings;
import android.view.WindowManager;

/**
 * What Android 5 to 7 do differently. They have no Android 8 features such as overlay windows of the new kind,
 * and on Android 5 and 6 apps can't be floating windows, so they open over the whole desktop instead.
 * Android 5 to 7 also can't be told which home screen to use, so there the desktop is not a home screen (see NavService).
 */
final class Old {
    /** Android 8 or newer: everything works as designed. */
    static final boolean NEW = Build.VERSION.SDK_INT >= 26;

    /** Whether apps can open as floating windows: Android 8 and newer, or Android 7 with the setting the PC turns on. */
    static boolean windows(Context c) {
        if (NEW) return true;
        return Build.VERSION.SDK_INT >= 24 && Settings.Global.getInt(c.getContentResolver(), "enable_freeform_support", 0) != 0;
    }

    /** Whether the app may draw over other apps. Android 5 gives this when the app is installed. */
    static boolean canDrawOverlays(Context c) { return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c); }

    @SuppressWarnings("deprecation")
    static int overlayType() {
        return NEW ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private Old() {}
}