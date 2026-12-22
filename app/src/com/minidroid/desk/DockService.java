package com.minidroid.desk;

import android.accessibilityservice.AccessibilityService;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.provider.Telephony;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/** The dock: a launcher for apps and the back, home, recent-apps and volume buttons, above the app windows. */
public class DockService extends Service {
    // File managers that don't say they are one, so they are recognised by name instead.
    private static final String[] FILE_MANAGERS = {
        "com.google.android.documentsui", "com.android.documentsui", "com.google.android.apps.nbu.files",
        "com.sec.android.app.myfiles", "com.mi.android.globalFileexplorer", "com.android.fileexplorer",
        "com.coloros.filemanager", "com.oneplus.filemanager", "com.huawei.hidisk",
    };

    /** Whether a session is on: the dock is showing. */
    static boolean on;

    private WindowManager wm;
    private static final int MAX_RECENT = 3;

    private LinearLayout dock;   // slides out from the left edge
    private LinearLayout icons;  // the part of the dock with the apps
    private View edge;           // a thin strip along the left edge that brings the dock out
    private View sideways;       // an invisible window that keeps the screen on its side (see Sideways)
    private final Runnable appsChanged = () -> { if (dock != null) { hide(); show(); } };
    private final Runnable iconsChanged = () -> { if (dock != null) fillIcons(); };
    private final Runnable slideAway = this::slideAway;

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
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        Apps.addChangeListener(appsChanged);
        Apps.addDockListener(iconsChanged);
        registerReceiver(usb, new IntentFilter(Fallback.USB_STATE));   // sticky: also reports the state now
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        startForeground(1, notification());
        on = true;
        holdSideways();
        if (dock == null) show();
        return START_NOT_STICKY;
    }

    @SuppressWarnings("deprecation")
    private Notification notification() {
        Notification.Builder b;
        if (Old.NEW) {
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(
                    new NotificationChannel("dock", "Dock", NotificationManager.IMPORTANCE_MIN));
            b = new Notification.Builder(this, "dock");
        } else b = new Notification.Builder(this).setPriority(Notification.PRIORITY_MIN);
        return b.setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("miniDroid desktop is on")
                .setContentText("By SKETech").build();
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        hide();
        show();
    }

    @Override public void onDestroy() {
        on = false;
        handler.removeCallbacks(unplugged);
        unregisterReceiver(usb);
        Apps.removeChangeListener(appsChanged);
        Apps.removeDockListener(iconsChanged);
        hide();
        if (sideways != null) wm.removeView(sideways);
        super.onDestroy();
    }

    private void hide() {
        handler.removeCallbacks(slideAway);
        if (dock != null) wm.removeView(dock);
        if (edge != null) wm.removeView(edge);
        dock = null;
        edge = null;
    }

    // Like Ubuntu's dock: hidden at the left edge, so apps get the whole screen. Touching the edge
    // with the mouse (or a finger) slides it out; it slides away once the mouse leaves it.
    private void show() {
        if (!Old.canDrawOverlays(this)) return;

        LinearLayout bar = new LinearLayout(this) {
            // The dock's own hover events, before they go to its icons: moving between icons is not leaving.
            @Override public boolean dispatchHoverEvent(MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_HOVER_EXIT) handler.postDelayed(slideAway, 600);
                else handler.removeCallbacks(slideAway);
                return super.dispatchHoverEvent(e);
            }
        };
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setGravity(Gravity.CENTER_HORIZONTAL);
        bar.setPadding(dp(5), dp(8), dp(5), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xE6182428);
        bg.setCornerRadius(dp(14));
        bg.setStroke(Math.max(1, dp(1)), 0x66FFFFFF);
        bar.setBackground(bg);

        TextView apps = new TextView(this);
        apps.setText("Apps");
        apps.setTextColor(Color.WHITE);
        apps.setTextSize(13);
        apps.setGravity(Gravity.CENTER);
        apps.setPadding(dp(4), dp(6), dp(4), dp(8));
        apps.setOnClickListener(v -> { goHome(); slideAway(); });
        bar.addView(apps);

        // With many apps or large text, this part gets shorter and scrolls, so the buttons below always fit.
        icons = new LinearLayout(this);
        icons.setOrientation(LinearLayout.VERTICAL);
        icons.setGravity(Gravity.CENTER_HORIZONTAL);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(icons);
        bar.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        addLine(bar);

        addButton(bar, R.drawable.nav_back, "Back", () -> NavService.press(AccessibilityService.GLOBAL_ACTION_BACK));
        // On Android 5 to 7 the desktop isn't the home screen, so Home goes straight to it.
        addButton(bar, R.drawable.nav_home, "Home", () -> { if (!Old.NEW || !NavService.press(AccessibilityService.GLOBAL_ACTION_HOME)) goHome(); return true; });
        addButton(bar, R.drawable.nav_recents, "Recent apps", () -> NavService.press(AccessibilityService.GLOBAL_ACTION_RECENTS));
        addVolumeButton(bar, R.drawable.volume_up, "Volume up", AudioManager.ADJUST_RAISE);
        addVolumeButton(bar, R.drawable.volume_down, "Volume down", AudioManager.ADJUST_LOWER);

        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("h:mm");
        clock.setFormat24Hour("H:mm");
        clock.setTextColor(Color.WHITE);
        clock.setTextSize(13);
        clock.setGravity(Gravity.CENTER);
        clock.setPadding(0, dp(8), 0, 0);
        bar.addView(clock);

        WindowManager.LayoutParams lp = overlay(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.LEFT | Gravity.CENTER_VERTICAL;
        lp.x = dp(6);
        lp.setTitle("miniDroid dock");
        bar.setVisibility(View.GONE);   // a hidden dock has no size, so it doesn't block clicks
        dock = bar;
        // Usually the app list is already loaded and the icons go in before the dock is shown.
        fillIcons();
        wm.addView(bar, lp);

        View strip = new View(this);
        strip.setOnHoverListener((v, e) -> { if (e.getActionMasked() == MotionEvent.ACTION_HOVER_ENTER) slideOut(); return true; });
        strip.setOnTouchListener((v, e) -> { if (e.getActionMasked() == MotionEvent.ACTION_DOWN) slideOut(); return true; });
        WindowManager.LayoutParams stripLp = overlay(dp(4), WindowManager.LayoutParams.MATCH_PARENT);
        stripLp.gravity = Gravity.LEFT | Gravity.TOP;
        stripLp.setTitle("miniDroid dock edge");
        edge = strip;
        wm.addView(strip, stripLp);
    }

    // Separate from the dock, which is taken down and put up again whenever the screen changes.
    private void holdSideways() {
        if (sideways != null || !Sideways.wanted(this) || !Old.canDrawOverlays(this)) return;
        WindowManager.LayoutParams lp = overlay(1, 1);
        lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        lp.gravity = Gravity.LEFT | Gravity.TOP;
        lp.screenOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
        lp.setTitle("miniDroid sideways");
        sideways = new View(this);
        wm.addView(sideways, lp);
    }

    private static WindowManager.LayoutParams overlay(int w, int h) {
        return new WindowManager.LayoutParams(w, h, Old.overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
    }

    private void slideOut() {
        handler.removeCallbacks(slideAway);
        handler.postDelayed(slideAway, 2500);   // in case the mouse never comes in, or there is no mouse
        if (dock == null) return;
        if (dock.getVisibility() != View.VISIBLE) {
            dock.setVisibility(View.VISIBLE);
            dock.setAlpha(0f);
            dock.setTranslationX(-dp(80));
        }
        dock.animate().translationX(0).alpha(1f).setDuration(150).start();   // also turns back a slide away
    }

    private void slideAway() {
        handler.removeCallbacks(slideAway);
        if (dock == null || dock.getVisibility() != View.VISIBLE) return;
        LinearLayout bar = dock;
        bar.animate().translationX(-dp(80)).alpha(0f).setDuration(150)
                .withEndAction(() -> bar.setVisibility(View.GONE)).start();
    }

    // Opens the desktop the way the Home button does, because naming the activity would make a second copy
    // of it. If the phone didn't accept the desktop as its home screen, naming it is the only way.
    private void goHome() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo r = getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        if (r == null || !getPackageName().equals(r.activityInfo.packageName)) home = new Intent(this, DeskActivity.class);
        startActivity(home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private interface Press { boolean run(); }

    private void addButton(LinearLayout bar, int icon, String label, Press press) {
        ImageView b = systemButton(bar, icon, label);
        b.setOnClickListener(v -> {
            if (!press.run()) Toast.makeText(this, label + " needs the miniDroid dock buttons service. Right-click goes back.", Toast.LENGTH_SHORT).show();
            slideAway();
        });
    }

    // The dock stays out after a click, because changing the volume usually takes a few.
    private void addVolumeButton(LinearLayout bar, int icon, String label, int direction) {
        systemButton(bar, icon, label).setOnClickListener(v -> {
            ((AudioManager) getSystemService(AUDIO_SERVICE)).adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI);
            handler.removeCallbacks(slideAway);
            handler.postDelayed(slideAway, 4000);   // moving the mouse over the dock cancels this
        });
    }

    private ImageView systemButton(LinearLayout bar, int icon, String label) {
        ImageView b = new ImageView(this);
        b.setImageResource(icon);
        b.setContentDescription(label);
        if (Old.NEW) b.setTooltipText(label);
        b.setPadding(dp(8), dp(6), dp(8), dp(6));
        bar.addView(b, new LinearLayout.LayoutParams(dp(40), dp(32)));
        return b;
    }

    private void addLine(LinearLayout to) {
        View line = new View(this);
        line.setBackgroundColor(0x40FFFFFF);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(30), Math.max(1, dp(1)));
        size.setMargins(0, dp(5), 0, dp(5));
        to.addView(line, size);
    }

    // The pinned apps, then the latest others opened in this session.
    private void fillIcons() {
        LinearLayout to = icons;
        Apps.get(this, all -> {
            if (to != icons) return;
            to.removeAllViews();
            List<Apps.App> pinned = pinned(this, all);
            for (Apps.App a : pinned) addIcon(to, a);
            int n = 0;
            for (ComponentName name : Apps.recent()) {
                Apps.App a = Apps.byName(all, name);
                if (a == null || pinned.contains(a) || n == MAX_RECENT) continue;
                if (n++ == 0) addLine(to);
                addIcon(to, a);
            }
        });
    }

    private void addIcon(LinearLayout to, Apps.App a) {
        ImageView iv = new ImageView(this);
        // Its own copy: the desktop draws the same icon at another size.
        Drawable.ConstantState shared = a.icon.getConstantState();
        iv.setImageDrawable(shared == null ? a.icon : shared.newDrawable(getResources()));
        iv.setContentDescription(a.label);
        if (Old.NEW) iv.setTooltipText(a.label);
        iv.setPadding(dp(4), dp(4), dp(4), dp(4));
        iv.setOnClickListener(v -> { Apps.open(this, a); slideAway(); });
        to.addView(iv, new LinearLayout.LayoutParams(dp(44), dp(44)));
    }

    /** The apps in the dock: the person's choice, or the usual ones. */
    static List<Apps.App> pinned(Context c, List<Apps.App> all) {
        List<ComponentName> chosen = Apps.pins(c);
        if (chosen == null) return usual(c, all);
        List<Apps.App> out = new ArrayList<>();
        for (ComponentName n : chosen) add(out, Apps.byName(all, n));
        return out;
    }

    /**
     * The usual apps, in order: files, browser, gallery, camera, messages, settings. They are found
     * by what they do rather than by name, so this works in any language. Missing ones are skipped.
     */
    private static List<Apps.App> usual(Context c, List<Apps.App> all) {
        int defaults = PackageManager.MATCH_DEFAULT_ONLY;
        List<Apps.App> out = new ArrayList<>();

        Apps.App files = find(c, all, category("android.intent.category.APP_FILES"), 0);
        for (int i = 0; files == null && i < FILE_MANAGERS.length; i++) files = byPackage(all, FILE_MANAGERS[i]);
        add(out, files);

        add(out, find(c, all, new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
                .addCategory(Intent.CATEGORY_BROWSABLE), defaults));

        Apps.App gallery = find(c, all, category(Intent.CATEGORY_APP_GALLERY), 0);
        if (gallery == null) gallery = find(c, all, new Intent(Intent.ACTION_VIEW)
                .setDataAndType(Uri.parse("content://media/external/images/media/1"), "image/*"), defaults);
        add(out, gallery);

        add(out, find(c, all, new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), defaults));

        Apps.App messages = byPackage(all, Telephony.Sms.getDefaultSmsPackage(c));
        if (messages == null) messages = find(c, all, category(Intent.CATEGORY_APP_MESSAGING), 0);
        add(out, messages);

        add(out, find(c, all, new Intent(Settings.ACTION_SETTINGS), defaults));
        return out;
    }

    private static Intent category(String c) { return new Intent(Intent.ACTION_MAIN).addCategory(c); }

    /** The app that handles i: the person's chosen default if there is one, otherwise the first that can. */
    private static Apps.App find(Context c, List<Apps.App> all, Intent i, int flags) {
        PackageManager pm = c.getPackageManager();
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
