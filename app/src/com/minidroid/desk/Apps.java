package com.minidroid.desk;

import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Lists installed apps and opens them in floating windows. */
final class Apps {
    static final class App {
        String label;
        ComponentName name;
        Drawable icon;
    }

    private static final int WINDOWING_MODE_FREEFORM = 5;
    private static int cascade = 0;

    static List<App> load(Context c) {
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
            out.add(a);
        }
        Collections.sort(out, (x, y) -> x.label.compareToIgnoreCase(y.label));
        return out;
    }

    static void open(Context c, App a) {
        Point s = new Point();
        ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealSize(s);
        float d = c.getResources().getDisplayMetrics().density;
        int step = (int) (28 * d) * (cascade++ % 4);
        int w = s.x * 58 / 100, h = s.y * 66 / 100;
        int left = s.x * 12 / 100 + step, top = (int) (34 * d) + step / 2;

        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(a.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        Bundle b = ActivityOptions.makeBasic()
                .setLaunchBounds(new Rect(left, top, left + w, top + h)).toBundle();
        b.putInt("android.activity.windowingMode", WINDOWING_MODE_FREEFORM);
        try {
            c.startActivity(i, b);
        } catch (Exception e) {
            Toast.makeText(c, "Could not open " + a.label, Toast.LENGTH_SHORT).show();
        }
    }

    private Apps() {}
}
