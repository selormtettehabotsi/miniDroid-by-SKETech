package com.minidroid.desk;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** The desktop: a search box and a grid of every app. */
public class DeskActivity extends Activity {
    private List<Apps.App> all = new ArrayList<>();
    private final List<Apps.App> shown = new ArrayList<>();
    private EditText search;
    private GridView grid;
    private final Runnable appsChanged = this::reload;
    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int p) { return shown.get(p); }
        @Override public long getItemId(int p) { return p; }
        @Override public View getView(int p, View v, ViewGroup parent) {
            LinearLayout cell = (LinearLayout) v;
            if (cell == null) {
                cell = new LinearLayout(DeskActivity.this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setPadding(0, dp(8), 0, dp(8));
                cell.addView(new ImageView(DeskActivity.this), dp(48), dp(48));
                TextView t = new TextView(DeskActivity.this);
                t.setTextColor(Color.WHITE);
                t.setTextSize(13);
                t.setMaxLines(1);
                t.setEllipsize(TextUtils.TruncateAt.END);
                t.setGravity(Gravity.CENTER);
                t.setPadding(dp(4), dp(6), dp(4), 0);
                cell.addView(t, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            Apps.App a = shown.get(p);
            ((ImageView) cell.getChildAt(0)).setImageDrawable(a.icon);
            ((TextView) cell.getChildAt(1)).setText(a.label);
            return cell;
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Fallback.becomeHome(this);   // miniDroid.ps1 starts this activity before making it the home screen
        Sideways.read(this, getIntent());
        Sideways.hold(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setFitsSystemWindows(true);
        getWindow().setBackgroundDrawable(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF14323F, 0xFF1F5A5E, 0xFF3D7A64}));
        getWindow().setStatusBarColor(0x33000000);
        getWindow().setNavigationBarColor(0x33000000);

        search = new EditText(this);
        search.setHint("Search apps");
        search.setHintTextColor(0xCCFFFFFF);
        search.setTextColor(Color.WHITE);
        search.setTextSize(15);
        search.setSingleLine(true);
        search.setPadding(dp(16), dp(8), dp(16), dp(8));
        GradientDrawable box = new GradientDrawable();
        box.setColor(0x40000000);
        box.setCornerRadius(dp(10));
        search.setBackground(box);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(dp(360), ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.setMargins(0, dp(14), 0, dp(10));
        root.addView(search, sp);

        grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(112));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setClipToPadding(false);
        grid.setPadding(dp(32), 0, dp(32), dp(24));
        GradientDrawable chosen = new GradientDrawable();   // marks the app the controller or arrow keys are on
        chosen.setColor(0x40FFFFFF);
        chosen.setCornerRadius(dp(10));
        grid.setSelector(chosen);
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((p, v, pos, id) -> launch(shown.get(pos)));
        grid.setOnItemLongClickListener((p, v, pos, id) -> { menu(v, shown.get(pos)); return true; });
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        grid.requestFocus();

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) { filter(); }
            @Override public void afterTextChanged(Editable e) {}
        });
        search.setOnEditorActionListener((v, action, ev) -> {
            boolean up = ev != null && ev.getAction() == android.view.KeyEvent.ACTION_UP;
            if (!up && !shown.isEmpty()) launch(shown.get(0));
            return true;
        });
    }

    @Override protected void onStart() {
        super.onStart();
        Apps.addChangeListener(appsChanged);
        reload();
        if (Old.NEW) startForegroundService(new Intent(this, DockService.class));
        else startService(new Intent(this, DockService.class));
    }

    // miniDroid.ps1 has to start the desktop as an ordinary app before Android accepts it as the home
    // screen. Once the home screen opens, that first copy is closed, so there is only one desktop.
    @Override protected void onResume() {
        super.onResume();
        if (!isHome(getIntent())) return;
        for (ActivityManager.AppTask t : ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).getAppTasks()) {
            Intent i = t.getTaskInfo().baseIntent;
            boolean desktop = i.getComponent() != null && DeskActivity.class.getName().equals(i.getComponent().getClassName());
            if (desktop && !isHome(i)) t.finishAndRemoveTask();
        }
    }

    // While the first copy is in front, Android gives it the request to open the home screen instead of
    // opening one, so it closes and passes the request on.
    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        Sideways.read(this, i);
        Sideways.hold(this);
        if (!isHome(i) || isHome(getIntent())) return;
        finishAndRemoveTask();
        getApplicationContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private static boolean isHome(Intent i) { return i != null && i.hasCategory(Intent.CATEGORY_HOME); }

    @Override protected void onStop() {
        Apps.removeChangeListener(appsChanged);
        super.onStop();
    }

    private void reload() {
        Apps.get(this, apps -> { all = apps; filter(); });
    }

    // With a controller: the D-pad or left stick chooses an app, A opens it and B clears the search. The other
    // buttons do nothing here; left alone, Android would type with them (Y is a space).
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int key = e.getKeyCode();
        boolean up = e.getAction() == KeyEvent.ACTION_UP;
        if (KeyEvent.isGamepadButton(key)) {
            int at = grid.hasFocus() ? grid.getSelectedItemPosition() : -1;
            if (up && key == KeyEvent.KEYCODE_BUTTON_A && at >= 0 && at < shown.size()) launch(shown.get(at));
            if (up && key == KeyEvent.KEYCODE_BUTTON_B) onBackPressed();
            return true;
        }
        boolean arrow = key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT || key == KeyEvent.KEYCODE_DPAD_UP;
        boolean toApps = key == KeyEvent.KEYCODE_DPAD_DOWN || (arrow && e.isFromSource(InputDevice.SOURCE_JOYSTICK));
        if (toApps && !up && (search.hasFocus() || grid.getSelectedItemPosition() < 0)) {
            grid.requestFocusFromTouch();
            grid.setSelection(0);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override public void onBackPressed() { search.setText(""); }

    // Holding the mouse button on an app. (Right-click is Back.)
    private void menu(View at, Apps.App a) {
        PopupMenu m = new PopupMenu(this, at);
        if (!a.fullScreen) {
            m.getMenu().add("Open full screen").setOnMenuItemClickListener(i -> { search.setText(""); Apps.openFullScreen(this, a); return true; });
            m.getMenu().add("Open in a new window").setOnMenuItemClickListener(i -> { search.setText(""); Apps.openWindow(this, a); return true; });
        }
        List<ComponentName> pins = new ArrayList<>();
        for (Apps.App p : DockService.pinned(this, all)) pins.add(p.name);
        boolean pinned = pins.contains(a.name);
        m.getMenu().add(pinned ? "Remove from dock" : "Add to dock").setOnMenuItemClickListener(i -> {
            if (pinned) pins.remove(a.name); else pins.add(a.name);
            Apps.setPins(this, pins);
            return true;
        });
        m.show();
    }

    private void launch(Apps.App a) {
        search.setText("");
        Apps.open(this, a);
    }

    private void filter() {
        String q = search.getText().toString().trim().toLowerCase();
        shown.clear();
        for (Apps.App a : all) if (a.label.toLowerCase().contains(q)) shown.add(a);
        adapter.notifyDataSetChanged();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
