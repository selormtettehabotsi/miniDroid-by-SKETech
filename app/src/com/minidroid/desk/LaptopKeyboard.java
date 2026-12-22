package com.minidroid.desk;

import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;

/**
 * An input method with no on-screen keys, so the laptop keyboard can be used without losing half the screen.
 * If it is still the phone's keyboard while the phone is not plugged into a PC (the cable came out before
 * the phone was put back), it hands over to the phone's previous keyboard, so the phone can be typed on.
 */
public class LaptopKeyboard extends InputMethodService {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable check = () -> { if (!Fallback.pluggedIntoPc(this)) handOver(); };

    @Override public boolean onEvaluateInputViewShown() { super.onEvaluateInputViewShown(); return false; }
    @Override public boolean onEvaluateFullscreenMode() { return false; }

    @Override public void onBindInput() { super.onBindInput(); checkSoon(); }

    @Override public void onStartInput(EditorInfo e, boolean restarting) {
        super.onStartInput(e, restarting);
        checkSoon();
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(check);
        super.onDestroy();
    }

    private void checkSoon() {
        handler.removeCallbacks(check);
        handler.post(check);   // not from inside the callback, which is still setting up the input
    }

    @SuppressWarnings("deprecation")
    private void handOver() {
        if (Build.VERSION.SDK_INT >= 28) {
            if (!switchToPreviousInputMethod()) switchToNextInputMethod(false);
        } else {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            IBinder token = getWindow().getWindow().getAttributes().token;
            if (!imm.switchToLastInputMethod(token)) imm.switchToNextInputMethod(token, false);
        }
    }
}
