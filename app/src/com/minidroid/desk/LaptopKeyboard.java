package com.minidroid.desk;

import android.inputmethodservice.InputMethodService;

/** An input method with no on-screen keys, so the laptop keyboard can be used without losing half the screen. */
public class LaptopKeyboard extends InputMethodService {
    @Override public boolean onEvaluateInputViewShown() { super.onEvaluateInputViewShown(); return false; }
    @Override public boolean onEvaluateFullscreenMode() { return false; }
}
