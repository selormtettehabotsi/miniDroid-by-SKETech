package com.minidroid.desk;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import java.util.Random;

/**
 * The controller test: lights every button that arrives from the PC and says which haven't been pressed yet.
 * It is also a small game, to press the button that is asked for.
 */
public class ControllerTest extends Activity {
    static final int A = 0, B = 1, X = 2, Y = 3, UP = 4, DOWN = 5, LEFT = 6, RIGHT = 7, LB = 8, RB = 9, LT = 10, RT = 11,
            L3 = 12, R3 = 13, SELECT = 14, START = 15, LSTICK = 16, RSTICK = 17, COUNT = 18;
    static final String[] XBOX = {"A", "B", "X", "Y", "Up", "Down", "Left", "Right", "LB", "RB", "LT", "RT",
            "L3", "R3", "Back", "Start", "Left stick", "Right stick"};
    static final String[] PLAYSTATION = {"Cross", "Circle", "Square", "Triangle", "Up", "Down", "Left", "Right", "L1", "R1", "L2", "R2",
            "L3", "R3", "Share", "Options", "Left stick", "Right stick"};
    static final int[] COLOR = {0xFF4ADE80, 0xFFF87171, 0xFF60A5FA, 0xFFFACC15};
    static final long ROUND = 30000;

    final boolean[] down = new boolean[COUNT], seen = new boolean[COUNT];
    float lx, ly, rx, ry;
    boolean playing, finished;
    int target, score, misses, best;
    long endsAt, startHeldSince, selectHeldSince;
    final Random random = new Random();
    Pad view;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        best = getPreferences(MODE_PRIVATE).getInt("best", 0);
        boolean[] before = state == null ? null : state.getBooleanArray("seen");
        if (before != null) System.arraycopy(before, 0, seen, 0, COUNT);
        view = new Pad(this);
        setContentView(view);
    }

    // Phones with little memory may close this while another app is in front.
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBooleanArray("seen", seen);
    }

    static int button(int key) {
        switch (key) {
            case KeyEvent.KEYCODE_BUTTON_A: return A;
            case KeyEvent.KEYCODE_BUTTON_B: return B;
            case KeyEvent.KEYCODE_BUTTON_X: return X;
            case KeyEvent.KEYCODE_BUTTON_Y: return Y;
            case KeyEvent.KEYCODE_DPAD_UP: return UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return RIGHT;
            case KeyEvent.KEYCODE_BUTTON_L1: return LB;
            case KeyEvent.KEYCODE_BUTTON_R1: return RB;
            case KeyEvent.KEYCODE_BUTTON_L2: return LT;
            case KeyEvent.KEYCODE_BUTTON_R2: return RT;
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return L3;
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return R3;
            case KeyEvent.KEYCODE_BUTTON_SELECT: return SELECT;
            case KeyEvent.KEYCODE_BUTTON_START: return START;
            default: return -1;
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int b = button(e.getKeyCode());
        if (b < 0) return super.dispatchKeyEvent(e);
        if (e.getRepeatCount() == 0) set(b, e.getAction() == KeyEvent.ACTION_DOWN);
        return true;   // Android would take some of these as "go back"
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if ((e.getSource() & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK) return super.dispatchGenericMotionEvent(e);
        lx = e.getAxisValue(MotionEvent.AXIS_X);
        ly = e.getAxisValue(MotionEvent.AXIS_Y);
        rx = e.getAxisValue(MotionEvent.AXIS_Z);
        ry = e.getAxisValue(MotionEvent.AXIS_RZ);
        float hx = e.getAxisValue(MotionEvent.AXIS_HAT_X), hy = e.getAxisValue(MotionEvent.AXIS_HAT_Y);
        set(LEFT, hx < -0.5f);
        set(RIGHT, hx > 0.5f);
        set(UP, hy < -0.5f);
        set(DOWN, hy > 0.5f);
        set(LT, Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE)) > 0.3f);
        set(RT, Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS)) > 0.3f);
        set(LSTICK, Math.hypot(lx, ly) > 0.6);
        set(RSTICK, Math.hypot(rx, ry) > 0.6);
        view.invalidate();
        return true;
    }

    void set(int b, boolean on) {
        if (down[b] == on) return;
        down[b] = on;
        if (on) {
            seen[b] = true;
            if (playing) answer(b);
        }
        if (b == START) startHeldSince = on ? SystemClock.uptimeMillis() : 0;
        if (b == SELECT) selectHeldSince = on ? SystemClock.uptimeMillis() : 0;
        view.invalidate();
    }

    void answer(int b) {
        if (b == target) {
            score++;
            next();
        } else {
            misses++;
        }
    }

    void next() {
        int old = target;
        while (target == old) target = random.nextInt(COUNT);
    }

    void play() {
        playing = true;
        finished = false;
        score = misses = 0;
        startHeldSince = 0;
        next();
        endsAt = SystemClock.uptimeMillis() + ROUND;
        view.invalidate();
    }

    void advance() {
        long now = SystemClock.uptimeMillis();
        if (playing && now >= endsAt) {
            playing = false;
            finished = true;
            if (score > best) {
                best = score;
                getPreferences(MODE_PRIVATE).edit().putInt("best", best).apply();
            }
        }
        if (!playing && startHeldSince != 0 && now - startHeldSince > 1000) play();
        if (selectHeldSince != 0 && now - selectHeldSince > 1000) finish();
        if (playing || startHeldSince != 0 || selectHeldSince != 0) view.postInvalidateDelayed(50);
    }

    class Pad extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float u;   // the picture is 100 x 56 units

        Pad(Context c) {
            super(c);
            setBackgroundColor(0xFF0B1F17);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN && !playing) play();
            return true;
        }

        @Override protected void onDraw(Canvas c) {
            advance();
            u = Math.min(getWidth() / 100f, getHeight() / 56f);
            c.translate((getWidth() - 100 * u) / 2, (getHeight() - 56 * u) / 2);

            int n = 0;
            for (boolean s : seen) if (s) n++;
            if (playing) {
                text(c, "Press  " + name(target), 50, 5.5f, 4.2f, color(target));
                text(c, "Score " + score + "    Wrong " + misses + "    " + (endsAt - SystemClock.uptimeMillis() + 999) / 1000 + " s", 50, 10, 2.4f, 0xFFFFFFFF);
            } else {
                text(c, finished ? "Time! Score " + score + "   Best " + best : n == COUNT ? "All " + COUNT + " controls work" : n + " of " + COUNT + " controls work", 50, 5.5f, 4.2f, n == COUNT || finished ? 0xFF4ADE80 : 0xFFFFFFFF);
                text(c, "Press every button to check it. Hold Start to play, hold Back to leave.", 50, 10, 2.4f, 0xFFB6C9C0);
            }

            wide(c, LT, 14, 15); wide(c, LB, 14, 21); wide(c, RT, 86, 15); wide(c, RB, 86, 21);
            round(c, UP, 17, 28.5f); round(c, DOWN, 17, 41.5f); round(c, LEFT, 9, 35); round(c, RIGHT, 25, 35);
            round(c, ControllerTest.Y, 83, 28.5f); round(c, A, 83, 41.5f); round(c, ControllerTest.X, 75, 35); round(c, B, 91, 35);
            wide(c, SELECT, 42, 21); wide(c, START, 58, 21);
            stick(c, LSTICK, L3, 38, 37, lx, ly); stick(c, RSTICK, R3, 62, 37, rx, ry);
            text(c, n == 0 ? "Xbox name on top, PlayStation name below. A green tick means the button works."
                    : n < COUNT ? "Not pressed yet: " + missing() : "", 50, 54, n == 0 || n >= COUNT / 2 ? 2 : 1.6f, 0xFFB6C9C0);
        }

        String missing() {
            StringBuilder s = new StringBuilder();
            for (int b = 0; b < COUNT; b++) if (!seen[b]) s.append(s.length() == 0 ? "" : ", ").append(XBOX[b]);
            return s.toString();
        }

        String name(int b) {
            return XBOX[b].equals(PLAYSTATION[b]) ? XBOX[b] : XBOX[b] + " / " + PLAYSTATION[b];
        }

        int color(int b) {
            return b < 4 ? COLOR[b] : 0xFFE2E8F0;
        }

        int fill(int b) {
            return down[b] ? color(b) : playing && b == target ? 0xFF3F6B55 : 0xFF17382B;
        }

        void round(Canvas c, int b, float x, float y) {
            p.setColor(fill(b));
            c.drawCircle(x * u, y * u, 4 * u, p);
            label(c, b, x, y);
            tick(c, b, x + 3.6f, y - 3);
        }

        void wide(Canvas c, int b, float x, float y) {
            p.setColor(fill(b));
            c.drawRoundRect((x - 7) * u, (y - 2.5f) * u, (x + 7) * u, (y + 2.5f) * u, 2 * u, 2 * u, p);
            label(c, b, x, y);
            tick(c, b, x + 6.6f, y - 2);
        }

        void stick(Canvas c, int stick, int press, float x, float y, float dx, float dy) {
            p.setColor(fill(stick));
            c.drawCircle(x * u, y * u, 8 * u, p);
            p.setColor(down[press] ? 0xFFFACC15 : playing && press == target ? 0xFF7FB69B : 0xFF2F5D49);
            c.drawCircle((x + dx * 4) * u, (y + dy * 4) * u, 4 * u, p);
            text(c, XBOX[press], x + dx * 4, y + dy * 4 + 0.8f, 2.2f, down[press] ? 0xFF0B1F17 : 0xFFFFFFFF);
            text(c, XBOX[stick], x, y + 11, 2, 0xFFFFFFFF);
            tick(c, stick, x + 6.5f, y - 6.5f);
            tick(c, press, x + dx * 4 + 3, y + dy * 4 - 3);
        }

        void label(Canvas c, int b, float x, float y) {
            int ink = down[b] ? 0xFF0B1F17 : color(b);
            boolean same = XBOX[b].equals(PLAYSTATION[b]);
            text(c, XBOX[b], x, same ? y + 0.8f : y + 0.1f, 2.4f, ink);
            if (!same) text(c, PLAYSTATION[b], x, y + 2, 1.5f, ink);
        }

        void tick(Canvas c, int b, float x, float y) {
            if (!seen[b]) return;
            p.setColor(0xFF22C55E);
            c.drawCircle(x * u, y * u, 1.3f * u, p);
            p.setColor(0xFFFFFFFF);
            p.setStrokeWidth(0.4f * u);
            c.drawLine((x - 0.6f) * u, y * u, (x - 0.1f) * u, (y + 0.5f) * u, p);
            c.drawLine((x - 0.1f) * u, (y + 0.5f) * u, (x + 0.7f) * u, (y - 0.5f) * u, p);
        }

        void text(Canvas c, String s, float x, float y, float size, int color) {
            p.setColor(color);
            p.setTextSize(size * u);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText(s, x * u, y * u, p);
        }
    }
}
