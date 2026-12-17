# miniDroid

Use an Android phone as a desktop on your Windows PC. Apps open in floating windows, with a dock, an app menu, and your PC's mouse and keyboard. No root needed.

![Clock and Files open in floating windows](docs/screenshot.png)

By **SKETech**. See [the team](#the-team).

## What you need

- A Windows 10 or 11 PC
- An Android phone (see [Compatibility](#compatibility))
- A USB **data** cable (some cables only charge)

## Get started

1. On the phone, open **Settings > About phone** and tap **Build number** 7 times. Then open **Developer options** and turn on **USB debugging**.
2. Download the latest `miniDroid` zip from this project's Releases page and extract it.
3. Plug in the phone and accept the USB debugging prompt.
4. Double-click **miniDroid.cmd**.

The first run downloads [scrcpy](https://github.com/Genymobile/scrcpy), installs a small app on the phone and restarts the phone once.

Press **Alt + F4** to stop. The phone's own screen size, home screen and keyboard come back, and any floating windows close.

If the cable came out and the phone looks wrong, plug it back in and double-click **Restore phone.cmd**.

## Options

Run these in PowerShell from the miniDroid folder:

```powershell
powershell -ExecutionPolicy Bypass -File miniDroid.ps1 -Windowed
```

| Option | What it does |
|---|---|
| `-Windowed` | Starts in a window instead of full screen |
| `-Size 1280x720` | Sets the desktop resolution |
| `-TextScale 1.2` | Makes everything 20% bigger |
| `-Serial <id>` | Picks a phone when several are connected |
| `-Shortcut` | Adds a shortcut to your Windows desktop |
| `-Restore` | Puts the phone back to normal |
| `-Uninstall` | Puts the phone back, and removes the app and its settings |

## Compatibility

miniDroid needs Android 8.0 or newer. It has been tested on:

| Device | Android | Result |
|---|---|---|
| Samsung Galaxy Grand Prime (SM-G530H, under 1 GB RAM, LineageOS 18.1) | 11 | Works |
| Google Pixel 6 emulator | 15 | Works |

Other phones should work but are **untested**. Phone makers change how Android handles windows, so some may behave differently. Please open an issue with your phone's model and Android version, whether it works or not.

Known limits:

- The dock disappears while the Settings app is open. Android does this for security.
- Android limits the desktop to twice the phone's screen width, so low-resolution phones look a little soft.
- Sound plays on the PC on Android 11 and newer. On low-memory phones it stays on the phone.
- Xiaomi, Redmi and POCO phones also need **USB debugging (Security settings)** turned on.
- The PC side runs only on Windows for now. Help with macOS and Linux is welcome.
