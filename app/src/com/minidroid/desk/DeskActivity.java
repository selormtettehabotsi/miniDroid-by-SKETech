package com.minidroid.desk;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** The desktop: a grid of every app. */
public class DeskActivity extends Activity {
    private List<Apps.App> all = new ArrayList<>();
    private final List<Apps.App> shown = new ArrayList<>();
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
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setFitsSystemWindows(true);
        getWindow().setBackgroundDrawable(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF14323F, 0xFF1F5A5E, 0xFF3D7A64}));
        getWindow().setStatusBarColor(0x33000000);
        getWindow().setNavigationBarColor(0x33000000);

        GridView grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(112));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setClipToPadding(false);
        grid.setPadding(dp(32), 0, dp(32), dp(84)); // keeps the last row clear of the dock
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((p, v, pos, id) -> launch(shown.get(pos)));
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        grid.requestFocus();
    }

    @Override protected void onStart() {
        super.onStart();
        all = Apps.load(this);
        filter();
    }

    @Override public void onBackPressed() {}

    private void launch(Apps.App a) {
        Apps.open(this, a);
    }

    private void filter() {
        shown.clear();
        shown.addAll(all);
        adapter.notifyDataSetChanged();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
