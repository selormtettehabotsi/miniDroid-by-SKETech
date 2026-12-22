![miniDroid. Small phone. Big desktop. Use your Android phone as a desktop on your PC.](docs/banner.png)

# miniDroid by SKETech

Use an Android phone as a desktop on your Windows PC. It's a free, open-source alternative to Samsung DeX for phones that don't have a desktop mode, including old ones. Apps open in floating windows, with a dock, an app menu, and your PC's mouse and keyboard. No root needed.

![Clock and Files open in floating windows](docs/screenshot.png)

By **SKETech**. See [the team](#the-team).

## What you need

- A Windows 10 or 11 PC
- An Android phone (see [Compatibility](#compatibility))
- A USB **data** cable (some cables only charge)

## Get started

New to this? Follow the [step-by-step guide](docs/HOW-TO-USE.md).

1. On the phone, open **Settings > About phone** and tap **Build number** 7 times. Then open **Developer options** and turn on **USB debugging**.
2. Download the latest `miniDroid` zip from this project's Releases page and extract it.
3. Plug in the phone and accept the USB debugging prompt.
4. Double-click **miniDroid.cmd**.

The first run downloads [scrcpy](https://github.com/Genymobile/scrcpy), installs a small app on the phone and restarts the phone once.

Press **Alt + F4** to stop. The phone's own screen size, home screen and keyboard come back, and any floating windows close.

If the cable comes out during a session, the phone gets its own screen size, home screen and keyboard back after a few seconds. Floating windows stay open until you close them. Plug the phone back in within two hours and the PC puts back the rest by itself. After that, or if you restarted the PC, double-click **Restore phone.cmd**.

## Controllers

Connect a controller to the PC by cable, by Bluetooth, or over Wi-Fi with an app such as MONECT, and the phone sees it as a real controller. You can connect it before or during a session, and use several at once. On the desktop, the D-pad or left stick chooses an app, **A** opens it and **B** clears the search.

To check a controller, open **Controller test** on the desktop. Each button gets a green tick when you press it, and the ones not pressed yet are named at the bottom. Xbox and PlayStation names are both shown. Hold **Start** for a quick game of pressing the button it asks for, and hold **Back** to leave.

- The controller has to work as a gamepad in Windows. In MONECT, use its gamepad layout.
- A game has to support controllers. Games made only for touch don't react to one, and some games use only a few of the buttons.
- The phone doesn't make the controller vibrate.

## Options

Run these in PowerShell from the miniDroid folder:

```powershell
powershell -ExecutionPolicy Bypass -File miniDroid.ps1 -Windowed
```

| Option | What it does |
|---|---|
| `-Windowed` | Starts in a window instead of full screen |
| `-Smooth` | Puts smooth movement before sharpness: the usual picture size, at up to 60 frames a second if the phone can do it |
| `-Size 1080x600` | Sets the desktop resolution. A smaller one is softer, but easier for a slow phone. On a 1920x1080 PC, a strong phone can try `3840x2160` for a sharper picture |
| `-TextScale 1.2` | Makes everything 20% bigger |
| `-Serial <id>` | Picks a phone when several are connected |
| `-Shortcut` | Adds a shortcut to your Windows desktop |
| `-Restore` | Puts the phone back to normal |
| `-Uninstall` | Puts the phone back, and removes the app and its settings |

## Compatibility

miniDroid works on Android 5.0 and newer. Android 5 and 6 have no floating windows, so there apps open over the whole desktop, and you switch between them with the dock. Android 7 and newer have floating windows. It has been tested on:

| Device | Android | Result |
|---|---|---|
| Samsung Galaxy Grand Prime (SM-G530H, under 1 GB RAM, LineageOS 18.1) | 11 | Works |
| Google Pixel 6 emulator | 15 | Works |
| Tecno C8 (720x1280, under 1 GB RAM) | 5.0 | Works, apps full screen |

Other phones should work but are **untested**. Phone makers change how Android handles windows, so some may behave differently. Please [send a phone report](https://github.com/selormtettehabotsi/miniDroid-by-SKETech/issues/new?template=phone-report.yml), whether it works or not.

Known limits:

- The dock disappears while the Settings app is open. Android does this for security. Middle-click returns to the desktop.
- If the cable comes out during a session on Android 11 or newer, the phone keeps gesture navigation until you plug it back into the PC.
- The desktop is drawn at your PC screen's own resolution when the phone can manage it, up to 1920 pixels across. Phones with less than about 3 GB of memory get a smaller picture on large PC screens, which looks a little softer.
- Phones with about 4 GB of memory or more can get a sharper picture, if their video encoder can send it: twice the PC's size on small PC screens such as 1366x768, and 2560 pixels across on PC screens wider than 1920. If the video fails, or apps are slow in two sessions, miniDroid goes back to the usual size on that phone. To let it try again, delete the phone's `.sharper.txt` file in the `state` folder.
- The picture is sent 60 times a second at the usual size, on phones with about 3 GB of memory or more whose video encoder can do it, and 30 times a second otherwise. The sharper sizes use 30; `-Smooth` chooses 60 instead.
- An app that was already open on the phone opens a second time, in a window. If you close that window and open the app again, the phone's own full-screen copy comes back. Hold the mouse button on the app and choose **Open in a new window**.
- Sound plays on the PC on Android 11 and newer. On Android 11 the phone must be unlocked when the desktop starts; miniDroid reminds you. On low-memory phones sound stays on the phone.
- Xiaomi, Redmi and POCO phones also need **USB debugging (Security settings)** turned on.
- The PC side runs only on Windows for now. Help with macOS and Linux is welcome.

## How it works

Android can show apps on a separate virtual display, but it turns that off on low-memory phones. miniDroid uses the phone's main display instead: it temporarily gives it the shape of your PC's screen, opens apps in Android's built-in freeform windows, and shows the result with scrcpy.

| Path | Purpose |
|---|---|
| `miniDroid.ps1` | Sets up the phone, runs scrcpy, restores the phone |
| `app/` | The phone app: desktop, dock, and a keyboard with no on-screen keys |
| `app/oldphones/` | Adds controllers on phones with a Linux kernel older than 3.15 |
| `app/build.ps1` | Builds the app with the Android SDK (no Gradle) |
| `package.ps1` | Makes the release zip |

### What it changes on the phone

During a session: screen size and density, home screen, keyboard, and navigation. Android's own back, home and recents bar is hidden so the desktop gets the whole screen (Android 11 and newer switch to gesture navigation for this; older versions hide the bar). The dock's back, home and recents buttons use an accessibility service, "miniDroid dock buttons", that can only press those three buttons and can't read the screen. All of this is restored when you stop. During a session the app also has permission to change secure settings (`WRITE_SECURE_SETTINGS`). It uses it only to reset the screen size if the cable comes out, and loses it when you stop. If the miniDroid keyboard is ever left on while the phone isn't plugged into a PC, it switches back to the phone's own keyboard. If the phone's clock is more than an hour wrong, it is set to match the PC.

Until you run `-Uninstall`: the miniDroid app, its permission to draw over other apps, and two developer settings (`enable_freeform_support` and `force_resizable_activities`). `-Uninstall` turns off only the ones miniDroid turned on.

The phone app has no internet permission and collects nothing.

## Build it yourself

Install Android Studio with an SDK platform and build tools, then run:

```powershell
powershell -ExecutionPolicy Bypass -File app\build.ps1
```

Your build is signed with your own key. If the official app is already on the phone, uninstall it first.

## The team

miniDroid was built by these members of SKETech:

- Selorm Tetteh-Abotsi ([@selormtettehabotsi](https://github.com/selormtettehabotsi))
- Kwesi Buabeng Bortei ([@kbbortei1](https://github.com/kbbortei1))

## Credits and license

- miniDroid is by **SKETech**, under the [MIT License](LICENSE).
- Screen mirroring and control come from [scrcpy](https://github.com/Genymobile/scrcpy) by Genymobile and Romain Vimont (Apache License 2.0). It is downloaded separately and is not part of this repository.

Android is a trademark of Google LLC. This project is not affiliated with Google, Samsung or Genymobile.
