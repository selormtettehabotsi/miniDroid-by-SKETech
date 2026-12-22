# How to use miniDroid by SKETech

You need a Windows 10 or 11 PC, an Android phone (8.0 or newer for the desktop; 5.0 to 7 only show the phone's own screen), and a USB cable that can transfer data.

## Part 1: Prepare the phone (once)

1. Open **Settings > About phone**.
2. Tap **Build number** 7 times, until it says you are a developer. On some phones it is under **Software information**.
3. Go back and open **Developer options**. It is often under **Settings > System**.
4. Turn on **USB debugging**.
5. On Xiaomi, Redmi and POCO phones, also turn on **USB debugging (Security settings)**.

## Part 2: Get miniDroid on the PC (once)

1. Open the [latest release](https://github.com/selormtettehabotsi/miniDroid-by-SKETech/releases/latest).
2. Under **Assets**, download the `miniDroid` zip file.
3. Right-click the zip and choose **Extract All**. Don't run it from inside the zip.

## Part 3: Start it for the first time

1. Save anything open on the phone. It will restart once.
2. Plug the phone into the PC and unlock it.
3. In the extracted folder, double-click **miniDroid.cmd**. If Windows shows a security warning, check that you downloaded the file from the link above before you allow it.
4. When the phone asks **Allow USB debugging?**, tick **Always allow from this computer** and tap **Allow**. miniDroid waits for this and then carries on by itself.
5. Click **Yes** when miniDroid asks to set up the phone, then wait for it to restart.
6. Unlock the phone, then click **OK** on the PC. The desktop opens in full screen.

## Part 4: Start it after that

Plug in and unlock the phone, then double-click **miniDroid.cmd**.

## Part 5: Use the desktop

| To do this | Do this |
|---|---|
| Show the dock | Move the mouse to the left edge of the screen. It slides out, and hides again when the mouse leaves |
| Open an app | Click its icon on the desktop or in the dock |
| Return to an app you opened | Click it in the dock. The last few you opened are below the line |
| Open an app full screen, or in a second window | Hold the mouse button on its icon on the desktop, then choose |
| Choose which apps are in the dock | Hold the mouse button on an app on the desktop, then click **Add to dock** or **Remove from dock** |
| Copy a file to the phone | Drag it from a PC folder onto the desktop (start with `-Windowed`, or press **left Alt + F** first). It goes to the phone's **Download** folder. An `.apk` file is installed instead |
| Find an app | Click **Search apps**, type its name and press **Enter** |
| Move a window | Drag the bar at the top of the window |
| Close a window | Click the **X** at its top right |
| Go back | Right-click, or click ◀ in the dock |
| Return to the desktop | Click **Apps** or ● in the dock, or middle-click |
| Switch between apps | Click ■ in the dock |
| Change the volume | Click the speaker buttons in the dock, or press **left Alt + Up** or **left Alt + Down** |
| Type | Click a text box and use the PC keyboard |
| Use a controller | Connect it to the PC by cable, Bluetooth or MONECT. D-pad or left stick to choose an app, A to open it |
| Check a controller | Open **Controller test** on the desktop and press every button. Hold **Back** to leave |
| Leave or return to full screen | Press **left Alt + F** |

## Part 6: Stop

1. Save your work in the phone's apps. Floating windows close when you stop.
2. Press **Alt + F4**.
3. Wait for the phone to return to its normal screen, then unplug it.

## If something goes wrong

| Problem | What to do |
|---|---|
| miniDroid keeps saying "Plug the phone into this PC" | Try another cable or USB port, and check that USB debugging is on |
| miniDroid keeps asking you to tap **Allow** | Unlock the phone and look for the prompt. If there is none, unplug the cable and plug it in again |
| The phone still looks like a desktop after stopping | If the cable came out, wait a few seconds. If it still looks wrong, plug it in and double-click **Restore phone.cmd** |
| The dock has disappeared | This is normal while Settings is open. Middle-click to return to the desktop |
| Clicking ◀ ● ■ in the dock says it "needs the miniDroid dock buttons service" | Stop and start miniDroid again. If it keeps happening, your phone may block this; right-click and middle-click still work |
| An app opens over the whole screen instead of in a window | It was already open on the phone. Hold the mouse button on its icon and choose **Open in a new window** |
| Movement isn't smooth enough | Start with `-Smooth` (see [Options](../README.md#options)). The picture is a little softer |
| It is slow | Close some windows. Phones with little memory manage two or three light apps |
| Websites won't open | Check the phone's Wi-Fi. Some networks need you to sign in through the browser first |

Still stuck? [Open an issue](https://github.com/selormtettehabotsi/miniDroid-by-SKETech/issues) with your phone's model, its Android version and what happened.

## Remove miniDroid

1. Plug in the phone.
2. Open the miniDroid folder, click the address bar, type `powershell` and press **Enter**.
3. Run this, then click **Yes**:

```powershell
powershell -ExecutionPolicy Bypass -File miniDroid.ps1 -Uninstall
```

4. Restart the phone, then delete the miniDroid folder from the PC.
