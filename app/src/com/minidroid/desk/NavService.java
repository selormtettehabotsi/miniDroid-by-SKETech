package com.minidroid.desk;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * Makes the dock's back, home and recent-apps buttons work, because an ordinary app can't press them
 * for other apps. It reads nothing on the screen. miniDroid.ps1 switches it on only during a session.
 *
 * On Android 5 to 7 the desktop can't be the home screen (see Fallback.becomeHome), so the phone's own one opens when
 * Home is pressed. There the service is also told which app comes to the front, only its name, and puts the desktop back
 * over the phone's home screen.
 */
public class NavService extends AccessibilityService {
    private static NavService running;
    private String phoneHome;   // the package of the phone's own home screen, on Android 5 to 7

    @Override protected void onServiceConnected() {
        running = this;
        if (Old.NEW) return;
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo r = getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        if (r == null || getPackageName().equals(r.activityInfo.packageName) || "android".equals(r.activityInfo.packageName)) return;
        phoneHome = r.activityInfo.packageName;
        AccessibilityServiceInfo info = getServiceInfo();
        info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        setServiceInfo(info);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (phoneHome == null || !DockService.on || e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || !phoneHome.contentEquals(e.getPackageName() == null ? "" : e.getPackageName())) return;
        startActivity(new Intent(this, DeskActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    @Override public void onInterrupt() {}

    @Override public boolean onUnbind(Intent i) {
        running = null;
        return super.onUnbind(i);
    }

    /** Presses a system button, such as GLOBAL_ACTION_BACK. False if the service is off. */
    static boolean press(int action) { return running != null && running.performGlobalAction(action); }

    /** Switches the service off, as the PC would at the end of a session. */
    static void stop() {
        if (running == null) return;
        if (Build.VERSION.SDK_INT >= 24) { running.disableSelf(); return; }
        // Older versions have no disableSelf, so take it out of the list of services the way the PC does. This needs
        // WRITE_SECURE_SETTINGS, which the app has during a session.
        try {
            String me = new ComponentName(running, NavService.class).flattenToString();
            String all = Settings.Secure.getString(running.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            List<String> others = new ArrayList<>();
            if (all != null) for (String s : all.split(":")) if (!s.isEmpty() && !s.equals(me)) others.add(s);
            Settings.Secure.putString(running.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                    others.isEmpty() ? null : TextUtils.join(":", others));
        } catch (Exception e) {
            Log.w("miniDroid", "Could not switch off the dock buttons service", e);
        }
    }
}