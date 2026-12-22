package com.minidroid.desk;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Process;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;

/**
 * What the phone does by itself when the cable comes out during a session. The PC can't restore the
 * phone then, and a script it started on the phone is stopped along with the phone's debugging service.
 */
final class Fallback {
    static final String USB_STATE = "android.hardware.usb.action.USB_STATE";
    static final String HOME = "com.minidroid.desk.Home";   // the desktop's home-screen role, an activity-alias
    private static final String POLICY_CONTROL = "policy_control", HIDE_NAV = "immersive.navigation=*";
    // This user's own id. An app may not pass USER_CURRENT (-2), as "wm density reset" does: Android refuses it.
    private static final int USER = Process.myUid() / 100000;

    /** Whether the phone has a USB data connection to a computer. */
    static boolean pluggedIntoPc(Context c) {
        Intent usb = c.registerReceiver(null, new IntentFilter(USB_STATE));
        if (usb != null) return usb.getBooleanExtra("connected", false);
        Intent battery = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return battery != null && battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) == BatteryManager.BATTERY_PLUGGED_USB;
    }

    /**
     * Gives the phone back its own screen size, density, home screen and (on Android 10 and older) its
     * navigation bar, and switches off the dock buttons service. The keyboard hands itself back (see
     * LaptopKeyboard). Floating windows stay open; the person can close them.
     */
    static void restore(Context c) {
        resetDisplay();
        NavService.stop();
        showNavigationBar(c);
        // Stop being a home screen, so the phone's own launcher takes over. The next session turns it back on.
        c.getPackageManager().setComponentEnabledSetting(new ComponentName(c.getPackageName(), HOME),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        // A launcher that was running keeps the desktop's sideways layout, so start it afresh.
        ResolveInfo launcher = c.getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        if (launcher != null)
            ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).killBackgroundProcesses(launcher.activityInfo.packageName);
        c.startActivity(home);
    }

    // The same calls as "wm size reset" and "wm density reset". Android allows them only because the app targets
    // Android 8.1 (see AndroidManifest.xml). They also need WRITE_SECURE_SETTINGS, which
    // miniDroid.ps1 grants for the length of a session; without it they fail and the PC restores later.
    private static void resetDisplay() {
        try {
            Class<?> iwm = Class.forName("android.view.IWindowManager");
            Object wm = Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowManagerService").invoke(null);
            iwm.getMethod("clearForcedDisplaySize", int.class).invoke(wm, Display.DEFAULT_DISPLAY);
            if (Build.VERSION.SDK_INT >= 24)
                iwm.getMethod("clearForcedDisplayDensityForUser", int.class, int.class).invoke(wm, Display.DEFAULT_DISPLAY, USER);
            else iwm.getMethod("clearForcedDisplayDensity", int.class).invoke(wm, Display.DEFAULT_DISPLAY);
        } catch (Exception e) {
            Log.w("miniDroid", "Could not reset the screen size", e);
        }
    }

    // On Android 10 and older the PC hides the navigation bar with this setting, which the app may undo.
    // (On newer Android it switches to gesture navigation, which only the PC can switch back.)
    private static void showNavigationBar(Context c) {
        try {
            if (HIDE_NAV.equals(Settings.Global.getString(c.getContentResolver(), POLICY_CONTROL)))
                Settings.Global.putString(c.getContentResolver(), POLICY_CONTROL, null);
        } catch (Exception e) {
            Log.w("miniDroid", "Could not show the navigation bar", e);
        }
    }

    /**
     * Switches on the desktop's home-screen role; called when a session starts. Not on Android 5 to 7, which can't be told
     * to use it, and would ask the person which home screen to use instead (see NavService).
     */
    static void becomeHome(Context c) {
        if (!Old.NEW) return;
        PackageManager pm = c.getPackageManager();
        ComponentName home = new ComponentName(c.getPackageName(), HOME);
        if (pm.getComponentEnabledSetting(home) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            pm.setComponentEnabledSetting(home, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
    }

    private Fallback() {}
}
