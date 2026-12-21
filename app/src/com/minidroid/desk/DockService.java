package com.minidroid.desk;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** A dock that stays above the app windows. */
public class DockService extends Service {
    // Label fragments of the apps to pin, in order; ones that are not installed are skipped.
    private static final String[] PINNED = {"files", "browser", "chrome", "gallery", "camera", "messag", "settings"};

    private WindowManager wm;
    private View dock;
    private final Runnable appsChanged = () -> { if (dock != null) { hide(); show(); } };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        Apps.addChangeListener(appsChanged);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("dock", "Dock", NotificationManager.IMPORTANCE_MIN));
        startForeground(1, new Notification.Builder(this, "dock")
                .setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("miniDroid desktop is on")
                .setContentText("By SKETech").build());
        if (dock == null) show();
        return START_NOT_STICKY;
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        hide();
        show();
    }

    @Override public void onDestroy() {
        Apps.removeChangeListener(appsChanged);
        hide();
        super.onDestroy();
    }

    private void hide() {
        if (dock != null) wm.removeView(dock);
        dock = null;
    }

    private void show() {
        wm = getSystemService(WindowManager.class);
        if (!Settings.canDrawOverlays(this)) return;

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(5), dp(12), dp(5));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xE6182428);
        bg.setCornerRadius(dp(14));
        bg.setStroke(Math.max(1, dp(1)), 0x66FFFFFF);
        bar.setBackground(bg);

        TextView apps = new TextView(this);
        apps.setText("Apps");
        apps.setTextColor(Color.WHITE);
        apps.setTextSize(14);
        apps.setGravity(Gravity.CENTER);
        apps.setPadding(dp(10), dp(8), dp(10), dp(8));
        apps.setOnClickListener(v -> startActivity(
                new Intent(this, DeskActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        bar.addView(apps);

        TextClock clock = new TextClock(this);
        clock.setTextColor(Color.WHITE);
        clock.setTextSize(14);
        clock.setPadding(dp(10), 0, 0, 0);
        bar.addView(clock);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.y = dp(6);
        lp.setTitle("miniDroid dock");
        dock = bar;
        // Usually the app list is already loaded and the icons go in before the dock is shown.
        Apps.get(this, all -> { if (dock == bar) addPinned(bar, all); });
        wm.addView(bar, lp);
    }

    private void addPinned(LinearLayout bar, List<Apps.App> all) {
        int at = 1;   // after the Apps button, before the clock
        for (Apps.App a : pinned(all)) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(a.icon);
            iv.setContentDescription(a.label);
            iv.setTooltipText(a.label);
            iv.setPadding(dp(5), dp(2), dp(5), dp(2));
            iv.setOnClickListener(v -> Apps.open(this, a));
            bar.addView(iv, at++, new LinearLayout.LayoutParams(dp(46), dp(40)));
        }
    }

    private List<Apps.App> pinned(List<Apps.App> all) {
        List<Apps.App> out = new ArrayList<>();
        for (String p : PINNED)
            for (Apps.App a : all)
                if (a.label.toLowerCase().contains(p) && !out.contains(a)) { out.add(a); break; }
        return out;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
