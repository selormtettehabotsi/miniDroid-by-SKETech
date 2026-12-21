package com.minidroid.desk;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.provider.Telephony;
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
    // File managers that don't say they are one, so they are recognised by name instead.
    private static final String[] FILE_MANAGERS = {
        "com.google.android.documentsui", "com.android.documentsui", "com.google.android.apps.nbu.files",
        "com.sec.android.app.myfiles", "com.mi.android.globalFileexplorer", "com.android.fileexplorer",
        "com.coloros.filemanager", "com.oneplus.filemanager", "com.huawei.hidisk",
    };

    private WindowManager wm;
    private View dock;
    private final Runnable appsChanged = () -> { if (dock != null) { hide(); show(); } };

    // If the cable stays out for a few seconds, the PC can't put the phone back, so the phone does.
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable unplugged = () -> {
        if (Fallback.pluggedIntoPc(this)) return;
        Fallback.restore(this);
        stopSelf();
    };
    private final BroadcastReceiver usb = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            handler.removeCallbacks(unplugged);
            if (!i.getBooleanExtra("connected", false)) handler.postDelayed(unplugged, 5000);
        }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        Apps.addChangeListener(appsChanged);
        registerReceiver(usb, new IntentFilter(Fallback.USB_STATE));   // sticky: also reports the state now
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
        handler.removeCallbacks(unplugged);
        unregisterReceiver(usb);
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

    /**
     * The apps to pin, in order: files, browser, gallery, camera, messages, settings. They are found
     * by what they do rather than by name, so this works in any language. Missing ones are skipped.
     */
    private List<Apps.App> pinned(List<Apps.App> all) {
        int defaults = PackageManager.MATCH_DEFAULT_ONLY;
        List<Apps.App> out = new ArrayList<>();

        Apps.App files = find(all, category("android.intent.category.APP_FILES"), 0);
        for (int i = 0; files == null && i < FILE_MANAGERS.length; i++) files = byPackage(all, FILE_MANAGERS[i]);
        add(out, files);

        add(out, find(all, new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
                .addCategory(Intent.CATEGORY_BROWSABLE), defaults));

        Apps.App gallery = find(all, category(Intent.CATEGORY_APP_GALLERY), 0);
        if (gallery == null) gallery = find(all, new Intent(Intent.ACTION_VIEW)
                .setDataAndType(Uri.parse("content://media/external/images/media/1"), "image/*"), defaults);
        add(out, gallery);

        add(out, find(all, new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), defaults));

        Apps.App messages = byPackage(all, Telephony.Sms.getDefaultSmsPackage(this));
        if (messages == null) messages = find(all, category(Intent.CATEGORY_APP_MESSAGING), 0);
        add(out, messages);

        add(out, find(all, new Intent(Settings.ACTION_SETTINGS), defaults));
        return out;
    }

    private static Intent category(String c) { return new Intent(Intent.ACTION_MAIN).addCategory(c); }

    /** The app that handles i: the person's chosen default if there is one, otherwise the first that can. */
    private Apps.App find(List<Apps.App> all, Intent i, int flags) {
        PackageManager pm = getPackageManager();
        List<ResolveInfo> found = new ArrayList<>();
        ResolveInfo preferred = pm.resolveActivity(i, flags);   // may be the "choose an app" screen
        if (preferred != null) found.add(preferred);
        found.addAll(pm.queryIntentActivities(i, flags));
        for (ResolveInfo r : found) {
            Apps.App a = byPackage(all, r.activityInfo.packageName);
            if (a != null) return a;
        }
        return null;
    }

    private static Apps.App byPackage(List<Apps.App> all, String pkg) {
        if (pkg != null) for (Apps.App a : all) if (a.name.getPackageName().equals(pkg)) return a;
        return null;
    }

    private static void add(List<Apps.App> out, Apps.App a) { if (a != null && !out.contains(a)) out.add(a); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
