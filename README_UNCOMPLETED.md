# Not finished yet: the 1.4 changes

The commits after 1.3 are on `main`, but **1.4 is not ready to release**. This file lists what has been tested, what still needs testing on a phone, and what to do before a release. Delete it when everything below is done.

## Tested on a phone

HTC 10 (LineageOS 18.1, Android 11) and Samsung SM-G530H (LineageOS 18.1, Android 11, under 1 GB of memory), on a 1366x768 PC screen at 100% scaling:

- First-time setup, the restart, and installing the app
- A full-screen session: desktop, keyboard, and the left dock with ◀, ● and ■
- Home, ● and **Apps** all return to the same desktop. They used to open a second one.
- An upright-only app opens in a tall, phone-shaped window
- Stopping: screen size, icon size, home-screen layout, 3-button navigation, keyboard and accessibility settings all came back
- A real cable pull (Samsung, and HTC 10 with the desktop at twice the PC's size): the phone got its own screen size, icon size, home screen and keyboard back by itself, and the PC restored its navigation setting within 10 seconds of plugging in again
- Controllers (Samsung, kernel 3.10), with a test Xbox 360 controller made by the driver MONECT uses: every button except Guide, both sticks and triggers, two at once, connecting and removing during a session, choosing and opening an app on the desktop
- The same with a test PlayStation 4 controller, except its right stick, which wasn't tried
- MONECT over Wi-Fi (Samsung), in its gamepad layout: all 18 controls in **Controller test**, and moving around in a real game
- The desktop's **Controller test**: all 18 controls, leaving and coming back, its game, and leaving with the controller
- The sharper desktop (Samsung, 540x960 screen): 1360x768 instead of 1080x600, also with Settings and upright-only apps full screen, and everything put back afterwards. Scrolling Settings, 9 in 10 frames took 25 ms or less (16 ms at 1080x600), which still fits the 30 frames a second sent to the PC. Settings opened in 3.7 s instead of 2.9 s (measured once).
- Updating the 1.3 app to 1.4, signed with the 1.3 key
- Sound on Android 11 only works if the phone is unlocked when the desktop starts. miniDroid now asks. (Its check for a locked phone never worked before 22 December 2026.)
- The dock's volume buttons (HTC 10)
- The desktop at twice the PC's size (HTC 10, 1440x2560 screen, 4 GB of memory): 2720x1536 on a 1366x768 PC. YouTube's pictures and text look crisper, at the same frame rate, and everything was put back afterwards.
- 15 minutes of that with a YouTube video, a calculator and a clock open, while charging: the battery went from 35.7 to 39.5 °C and stayed there, at about 30 frames a second while the video played. The phone lowered its top processor speed from 2.07 to 1.56 GHz, without a visible drop.
- Sound on the PC gets louder and quieter with the dock's volume buttons (measured)
- Asking the phone which video sizes it can send (HTC 10), and going back to the usual size on a phone marked as too slow
- Faster opening (HTC 10): the picture appears after about 11 seconds instead of 17
- Opening apps and choosing the dock's apps (HTC 10): apps already open on the phone open in a window, **Open full screen**, **Open in a new window**, **Add to dock**, **Remove from dock**, and the latest apps showing in the dock
- `-Smooth` (HTC 10): started at 1360x768 and set to 60 frames a second. The real frame rate wasn't measured.
- **Restore phone.cmd** after miniDroid was ended abruptly (HTC 10)
- Dropping a file onto the desktop copies it to the phone's Download folder (HTC 10, with a simulated drop)

Tecno C8 (Android 5.0.2, under 1 GB of memory, 1366x768 PC): the desktop at 1360x768 with the phone's apps, the dock (pointing at the left edge), apps opening full screen and staying sideways, Home (middle-click) bringing the desktop back, and all phone settings the same after a session. Android 5 can't dismiss the lock screen from the PC, so unlock it on the desktop with the mouse.

Android 5 and 6: floating windows aren't possible (Android refuses the commands for them), and the phone can't be told to use the desktop as its home screen, so the app brings the desktop back whenever the phone's own home screen opens.

## Tested on an Android 15 emulator

- A session, the left dock, and the dock's icons with the phone in French
- The sharper desktop with a 720x1280 screen: 1920x1080, a pretend cable pull, an upright desktop (720x1200), and the smaller size used if a phone won't turn its screen
- A pretend cable pull (the phone was told the cable was out): screen size, icon size and home screen came back
- The phone vanishing during a session and coming back: the PC restored its 3-button navigation by itself
- The "built for an older version of Android" warning no longer covers the desktop, during or after a session
- `-Uninstall` turns off only the developer settings miniDroid turned on

## Still to test on a phone

1. **Sharper desktop on a PC with display scaling** (125% or 150%). Not tested, because both PCs so far are at 100%.
2. **Android 8 to 10**, where the bar is hidden with `policy_control`.
3. **A real phone with Android 12 or newer.** On the emulator, parts of the screen were sometimes drawn black, in Android's own Settings too, so that looks like the emulator. The dock's buttons weren't clicked there.
4. **Real controllers**: one by cable and one by Bluetooth. Use **Controller test** on the desktop. Also a phone with a Linux kernel of 3.15 or newer, which uses scrcpy's own controller support instead of `app\oldphones`.
5. **Replacing an app signed with a different key** should offer to remove the old one.
6. **The sharper desktop on Android 8 to 10 and on a real 720p phone**, and a real cable pull with it. The sizes it chooses were checked by calculation for 3,960 combinations of phone, memory and PC screen.
7. **The sharper sizes on other phones.** Which size a phone gets was checked by calculation for 7 kinds of phone and 7 PC screens, but only the HTC 10 has run one. Useful to try, for 15 minutes each:
   - a phone with a 1080x2400 screen and 4 GB of memory or more, with a 1366x768 PC (2720x1536) and with a PC screen wider than 1920 (2560 across)
   - a phone with a MediaTek chip and a 1920x1080 PC, which should now get 1920x1072 without being resized
   - a strong phone and a 1920x1080 PC, started with `-Size 3840x2160`
8. **The slightly higher density on Android 8 to 12**, which makes everything about 3 to 6% bigger.
10. **The changes of 22 December on any phone but the HTC 10**: waiting for the phone, faster opening and closing, 60 frames a second, and the dock's menu and latest apps. On a phone with little memory, check that opening an app a second time isn't too heavy.
11. **Starting with no phone plugged in**, then plugging in a real one. The waiting window was tested by acting out the steps, and closed once for an unknown reason with a real phone.
12. **First-time setup and a cable pull with the faster opening and closing.** Both use the changed code and were last tested before it.
13. **Clicking one of the latest apps in the dock**, which should bring its window back. The phone locked before this could be tried.
14. **Dropping an `.apk` onto the desktop**, which scrcpy should install.
15. **Android 6 and 7.** Android 7 should get floating windows the same way as Android 8; not tried, as there is no Android 7 phone or emulator here. Also a cable pull on Android 5 to 7.
16. **Ghost touches.** While a session runs, the phone's own screen is dark but still takes touches. On the Tecno something touched the bottom of the screen about 25 times a second and opened apps. Check whether that was the phone or something resting on it.

## Known gaps

- After a cable pull on Android 11 and newer, the phone stays in gesture navigation until it is plugged into the PC again. Only the PC can switch navigation modes back. It waits two hours; after that, run **Restore phone.cmd**.
- After a cable pull, floating windows stay open until the phone is plugged in again. An app isn't allowed to close other apps' windows.
- If a phone blocks the dock buttons service, clicking ◀ ● ■ shows a message. Right-click (back) and middle-click (home) still work.
- Android 15's own taskbar crashed the emulator's system once, when a click landed while the screen was still changing size at the start of a session. The crash is in Android, not in miniDroid. If it happens on real phones, ignore clicks until the desktop is ready.
- "System UI isn't responding" appeared once on the Samsung when miniDroid was started about a minute after the phone was switched on. It hasn't come back.
- The HTC 10's own home screen crashed once while a session was closing. Android restarted it, and the phone's settings came back correctly.

## Before releasing 1.4

- Build `app\miniDroid.apk` with the signing key used for 1.3 (Selorm has it), so that phones with 1.3 just update.
- Run `package.ps1`. It refuses to package if `$appVersion` in `miniDroid.ps1` doesn't match the `versionCode` in `app\AndroidManifest.xml`. Both are 5 now.

## Next

- Games made only for touch: let controller buttons and keys press chosen places on the screen.
