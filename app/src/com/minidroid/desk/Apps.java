package com.minidroid.desk;

import android.app.ActivityOptions;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Lists installed apps and the controller test, and opens them. Apps open in floating windows. */
final class Apps {
    static final class App {
        String label;
        ComponentName name;
        Drawable icon;
        boolean portrait;   // the app only works upright, as on a phone
        boolean fullScreen;
    }

    private static final int WINDOWING_MODE_FULLSCREEN = 1, WINDOWING_MODE_FREEFORM = 5;
    private static int cascade = 0;

    // The desktop and the dock share one list, read off the main thread: loading every app's
    // icon is slow on low-memory phones. Everything below is used from the main thread only.
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());
    /** Takes the app list when it is loaded. (java.util.function.Consumer only came with Android 7.) */
    interface Consumer<T> { void accept(T t); }

    private static final List<Consumer<List<App>>> waiting = new ArrayList<>();
    private static final List<Runnable> listeners = new ArrayList<>();
    private static List<App> cache;
    private static int generation;
    private static boolean watching;

    /** Gives the app list to done: at once if it is loaded, otherwise as soon as it is. */
    static void get(Context context, Consumer<List<App>> done) {
        Context c = context.getApplicationContext();
        watch(c);
        if (cache != null) { done.accept(cache); return; }
        waiting.add(done);
        if (waiting.size() == 1) load(c);
    }

    /** Runs r whenever apps are installed, removed or changed, or the phone's language changes. */
    static void addChangeListener(Runnable r) { listeners.add(r); }

    static void removeChangeListener(Runnable r) { listeners.remove(r); }

    private static void load(Context c) {
        int started = generation;
        worker.execute(() -> {
            List<App> apps = read(c);
            main.post(() -> {
                if (started != generation) { load(c); return; }   // apps changed while reading
                cache = apps;
                List<Consumer<List<App>>> callbacks = new ArrayList<>(waiting);
                waiting.clear();
                for (Consumer<List<App>> done : callbacks) done.accept(apps);
            });
        });
    }

    private static void watch(Context c) {
        if (watching) return;
        watching = true;
        BroadcastReceiver changed = new BroadcastReceiver() {
            @Override public void onReceive(Context x, Intent i) {
                generation++;
                cache = null;
                for (Runnable r : new ArrayList<>(listeners)) r.run();
            }
        };
        IntentFilter packages = new IntentFilter();
        packages.addAction(Intent.ACTION_PACKAGE_ADDED);
        packages.addAction(Intent.ACTION_PACKAGE_REMOVED);
        packages.addAction(Intent.ACTION_PACKAGE_CHANGED);
        packages.addAction(Intent.ACTION_PACKAGE_REPLACED);
        packages.addDataScheme("package");
        c.registerReceiver(changed, packages);
        c.registerReceiver(changed, new IntentFilter(Intent.ACTION_LOCALE_CHANGED));   // labels are translated
    }

    private static List<App> read(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<App> out = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentActivities(q, 0)) {
            App a = new App();
            a.label = r.loadLabel(pm).toString();
            a.name = new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
            // The Files icon hands over to a second activity, which would lose the window size.
            if (a.name.getClassName().equals("com.android.documentsui.LauncherActivity"))
                a.name = new ComponentName(a.name.getPackageName(), "com.android.documentsui.files.FilesActivity");
            a.icon = r.loadIcon(pm);
            a.portrait = isPortrait(r.activityInfo.screenOrientation);
            out.add(a);
        }
        App test = new App();   // part of miniDroid, so it is only on the desktop and not in the phone's own app list
        test.label = "Controller test";
        test.name = new ComponentName(c, ControllerTest.class);
        test.icon = c.getDrawable(R.drawable.controller);
        test.fullScreen = true;
        out.add(test);
        Collections.sort(out, (x, y) -> x.label.compareToIgnoreCase(y.label));
        return out;
    }

    private static boolean isPortrait(int o) {
        return o == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT || o == ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                || o == ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT || o == ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT;
    }

    /** Opens an app, or brings it back if it was opened before in this session. */
    static void open(Context c, App a) {
        // An app that was already open on the phone would come back as it was, over the whole screen and laid out for
        // the phone, because Android doesn't turn an open app into a window. So the first time in a session it is
        // opened a second time, and the phone's own copy is left alone.
        boolean windows = Old.windows(c);
        start(c, a, a.fullScreen || !windows, windows && !a.fullScreen && !recent.contains(a.name));
    }

    static void openWindow(Context c, App a) { if (Old.windows(c)) start(c, a, false, true); else openFullScreen(c, a); }

    /** Fills the screen with an app, using the copy that already does if there is one. */
    static void openFullScreen(Context c, App a) { start(c, a, true, recent.contains(a.name) && !filling.contains(a.name)); }

    private static void start(Context c, App a, boolean fullScreen, boolean anew) {
        if (fullScreen) filling.add(a.name);
        if (!a.fullScreen) opened(a);
        Point s = new Point();
        ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealSize(s);
        float d = c.getResources().getDisplayMetrics().density;
        int wide = s.x * 58 / 100;
        // Apps that only work upright get a tall, phone-shaped window. In a wide one they are
        // stretched sideways or shown small with black bars, depending on the Android version.
        int h = s.y * (a.portrait ? 72 : 66) / 100;
        int w = a.portrait ? Math.min(Math.max(h * 9 / 16, (int) (360 * d)), wide) : wide;
        int step = (int) (28 * d) * (cascade++ % 4);
        int left = Math.min(s.x * 12 / 100 + step, s.x - w);
        int top = (int) (34 * d) + step / 2;

        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(a.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        if (anew) i.addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        // Android 5 and 6 have no windows: apps fill the screen, as they do on the phone.
        Bundle b = null;
        if (Build.VERSION.SDK_INT >= 24) {
            ActivityOptions o = ActivityOptions.makeBasic();
            if (!fullScreen) o.setLaunchBounds(new Rect(left, top, left + w, top + h));
            b = o.toBundle();
            b.putInt("android.activity.windowingMode", fullScreen ? WINDOWING_MODE_FULLSCREEN : WINDOWING_MODE_FREEFORM);
        }
        try {
            c.startActivity(i, b);
        } catch (Exception e) {
            Toast.makeText(c, "Could not open " + a.label, Toast.LENGTH_SHORT).show();
        }
    }

    // The apps opened during this session, latest first. Android doesn't tell an app which others are still open,
    // so a closed one stays listed; choosing it opens it again.
    private static final List<ComponentName> recent = new ArrayList<>();
    private static final Set<ComponentName> filling = new HashSet<>();   // those opened full screen
    private static final List<Runnable> dockListeners = new ArrayList<>();

    static List<ComponentName> recent() { return recent; }

    private static void opened(App a) {
        recent.remove(a.name);
        recent.add(0, a.name);
        dockChanged();
    }

    /** Runs r when the dock's apps change: one was opened, pinned or unpinned. */
    static void addDockListener(Runnable r) { dockListeners.add(r); }

    static void removeDockListener(Runnable r) { dockListeners.remove(r); }

    private static void dockChanged() { for (Runnable r : new ArrayList<>(dockListeners)) r.run(); }

    /** The apps the person chose for the dock, in order, or null if they never changed it. */
    static List<ComponentName> pins(Context c) {
        String saved = c.getSharedPreferences("dock", Context.MODE_PRIVATE).getString("pins", null);
        if (saved == null) return null;
        List<ComponentName> out = new ArrayList<>();
        for (String s : saved.split("\n")) {
            ComponentName n = ComponentName.unflattenFromString(s);
            if (n != null) out.add(n);
        }
        return out;
    }

    static void setPins(Context c, List<ComponentName> pins) {
        StringBuilder s = new StringBuilder();
        for (ComponentName n : pins) s.append(n.flattenToString()).append('\n');
        c.getSharedPreferences("dock", Context.MODE_PRIVATE).edit().putString("pins", s.toString()).apply();
        dockChanged();
    }

    static App byName(List<App> all, ComponentName n) {
        for (App a : all) if (a.name.equals(n)) return a;
        return null;
    }

    private Apps() {}
}
