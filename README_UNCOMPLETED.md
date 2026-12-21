# Not finished yet: the 1.4 changes

The commits after 1.3 are on `main`, but **1.4 is not ready to release**. This file lists what has been tested, what still needs testing on a phone, and what to do before a release. Delete it when everything below is done.

## Tested on a phone

HTC 10 with LineageOS 18.1 (Android 11), on a 1366x768 PC screen at 100% scaling:

- First-time setup, the restart, and installing the app
- A full-screen session: desktop, keyboard and (old, bottom) dock
- Stopping with Alt+F4, and **Restore phone.cmd**: everything came back
- Pulling the cable with the app still targeting Android 11: the home screen and keyboard came back by themselves, but the screen size didn't, because Android blocked the call. The app now targets Android 8.1 instead, and a small test app showed that Android 11 then allows the call. **The full cable pull hasn't been repeated with the current build.**
- Sound on Android 11 only works if the phone is unlocked when the desktop starts. miniDroid now asks.

## Still to test on a phone

1. **Cable pull with the current build.** Start a session, pull the cable while the desktop is showing, and wait 20 seconds. The phone should get back its own screen size, home screen and keyboard. If the size doesn't come back, plug in and run `adb logcat -d -s miniDroid`, then look for "Could not reset the screen size".
2. **The left dock.** Move the mouse to the left edge: the dock should slide out and hide again when the mouse leaves. ◀, ● and ■ should work. Android's own bar should be gone: a thin gesture handle on Android 11 and newer, hidden on Android 10 and older. After Alt+F4 the phone's usual navigation (3 buttons, 2 buttons or gestures) and its accessibility settings should come back.
3. **Apps that only work upright**, such as WhatsApp or Instagram, should open in a tall, phone-shaped window.
4. **Sharper desktop on a PC with display scaling** (125% or 150%). Not tested, because this PC is at 100%.
5. **Dock icons in another phone language.** They are now found by what the apps do, not by their English names.
6. **`-Uninstall`** should turn off only the developer settings miniDroid turned on. Installing over a 1.3 app signed with a different key should offer to replace it.
7. **Other Android versions**: 8–10 (the bar is hidden with `policy_control`), and 12 or newer (navigation overlays, accessibility service).
8. **Android 14 and newer** may show "This app was built for an older version of Android" when the desktop opens, because the app targets 8.1. If it does, decide:
   - keep 8.1: the phone puts back everything by itself after a cable pull;
   - go back to 11 (`targetSdkVersion="30"`): the home screen and keyboard come back by themselves, but the screen size waits for **Restore phone.cmd**.

## Known gaps

- After a cable pull on Android 11 and newer, the phone stays in gesture navigation until you plug it in and run **Restore phone.cmd**. Only the PC can switch navigation modes back.
- After a cable pull, floating windows stay open. An app isn't allowed to close other apps' windows.
- If a phone blocks the dock buttons service, clicking ◀ ● ■ shows a message. Right-click (back) and middle-click (home) still work.

## Before releasing 1.4

- **Build `app\miniDroid.apk` with the signing key used for 1.3.** The test builds were signed with a new key made on a tester's PC. A phone with 1.3 can't update to an app signed with a different key. miniDroid now offers to remove and reinstall in that case, but a release should just update.
- Run `package.ps1`. It now refuses to package if `$appVersion` in `miniDroid.ps1` doesn't match the `versionCode` in `app\AndroidManifest.xml`. Both are 5 now.
