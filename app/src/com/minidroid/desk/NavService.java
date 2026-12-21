package com.minidroid.desk;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Makes the dock's back, home and recent-apps buttons work, because an ordinary app can't press them
 * for other apps. It reads nothing on the screen. miniDroid.ps1 switches it on only during a session.
 */
public class NavService extends AccessibilityService {
    private static NavService running;

    @Override protected void onServiceConnected() { running = this; }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {}
    @Override public void onInterrupt() {}

    @Override public boolean onUnbind(Intent i) {
        running = null;
        return super.onUnbind(i);
    }

    /** Presses a system button, such as GLOBAL_ACTION_BACK. False if the service is off. */
    static boolean press(int action) { return running != null && running.performGlobalAction(action); }

    /** Switches the service off, as the PC would at the end of a session. */
    static void stop() { if (running != null) running.disableSelf(); }
}
