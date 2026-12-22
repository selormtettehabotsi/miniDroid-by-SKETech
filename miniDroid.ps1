<#
miniDroid - use an Android phone as a desktop on your PC.
Copyright (c) 2026 SKETech. MIT License.

  miniDroid.ps1              start the desktop
  miniDroid.ps1 -Windowed    start in a window instead of full screen
  miniDroid.ps1 -Restore     only put the phone back to normal
  miniDroid.ps1 -Uninstall   put the phone back, and remove the app and its settings
  miniDroid.ps1 -Shortcut    add a shortcut to the Windows desktop
Options:
  -Serial <id>       which phone to use when several are connected (see "adb devices")
  -Size <W>x<H>      desktop resolution, instead of the automatic one
  -TextScale <n>     1 is normal, 1.2 is 20% bigger
  -Smooth            up to 60 frames a second instead of a sharper picture
#>
[CmdletBinding()]
param(
    [switch]$Windowed, [switch]$Smooth, [switch]$Restore, [switch]$Uninstall, [switch]$Shortcut,
    [string]$Serial,
    [ValidatePattern('^(\d+x\d+)?$')][string]$Size,
    [ValidateRange(0.5, 2.0)][double]$TextScale = 1
)

$scrcpyVersion = '5.1'
$scrcpySha256  = 'c605b06a5875f54dcceecc499dcee0eca0e3102ecfacf738660c12dbcbdc78d4'
$app           = 'com.minidroid.desk'
$appVersion    = 5          # keep equal to versionCode in app/AndroidManifest.xml (package.ps1 checks)
$deskHome      = "$app/.Home"          # the desktop as a home screen (an alias of .DeskActivity)
$deskActivity  = "$app/.DeskActivity"
$deskIme       = "$app/.LaptopKeyboard"
$apk           = "$PSScriptRoot\app\miniDroid.apk"
$scrcpyDir     = "$PSScriptRoot\scrcpy\scrcpy-win64-v$scrcpyVersion"
$freeformKeys  = 'enable_freeform_support', 'force_resizable_activities'
$secureSettings = 'android.permission.WRITE_SECURE_SETTINGS'
$dockButtons   = "$app/.NavService"   # the accessibility service behind the dock's back, home and recents
$navOverlay    = 'com.android.internal.systemui.navbar'   # .threebutton, .twobutton or .gestural
$navModes      = @{ '0' = 'threebutton'; '1' = 'twobutton'; '2' = 'gestural' }
$hideNav       = 'immersive.navigation=*'
$hideOldAppWarning = 'debug.wm.disable_deprecated_target_sdk_dialog'
# The app's file on the phone, for comparing with app\miniDroid.apk. Android 5 and 6 have md5 but no sha256sum or cut.
# Nothing if the app isn't installed (sha256sum would wait for input).
$apkHash      = "p=`$(pm path $app); p=`${p#package:}; test `${#p} -gt 0 && { sha256sum `$p 2>/dev/null || md5 `$p; }"

Add-Type -AssemblyName System.Windows.Forms

function Show-Progress($text) {
    if (-not $script:splash) {
        $script:splash = New-Object Windows.Forms.Form -Property @{
            Text = 'miniDroid setup'; Width = 380; Height = 130; StartPosition = 'CenterScreen'
            FormBorderStyle = 'FixedDialog'; ControlBox = $false; TopMost = $true; BackColor = 'White'
        }
        $label = New-Object Windows.Forms.Label -Property @{ Dock = 'Fill'; TextAlign = 'MiddleCenter'; Font = 'Segoe UI,11' }
        $script:splash.Controls.Add($label)
        $script:splash.Show()
    }
    $script:splash.Controls[0].Text = $text
    $script:splash.Refresh()
}

function Hide-Progress {
    if ($script:splash) { $script:splash.Close(); $script:splash = $null }
}

# A small window with a Cancel button, for as long as the person has something to do on the phone.
function Show-Waiting($text) {
    if (-not $script:waiting) {
        Hide-Progress
        $script:cancelled = $false
        $script:waiting = New-Object Windows.Forms.Form -Property @{
            Text = 'miniDroid'; ClientSize = '430,190'; StartPosition = 'CenterScreen'; FormBorderStyle = 'FixedDialog'
            MaximizeBox = $false; MinimizeBox = $false; TopMost = $true; BackColor = 'White'
        }
        $label = New-Object Windows.Forms.Label -Property @{ Bounds = '20,15,390,120'; TextAlign = 'MiddleLeft'; Font = 'Segoe UI,10' }
        $button = New-Object Windows.Forms.Button -Property @{ Bounds = '320,145,90,30'; Text = 'Cancel' }
        $button.Add_Click({ $script:cancelled = $true })
        $script:waiting.Add_FormClosing({ $script:cancelled = $true })
        $script:waiting.Controls.AddRange(@($label, $button))
        $script:waiting.CancelButton = $button
        $script:waiting.Show()
    }
    if ($script:waiting.Controls[0].Text -ne $text) { $script:waiting.Controls[0].Text = $text }
}

function Hide-Waiting {
    if ($script:waiting) { $script:waiting.Dispose(); $script:waiting = $null }
}

function Stop-WithMessage($text) {
    Hide-Progress
    Hide-Waiting
    [void][Windows.Forms.MessageBox]::Show($text, 'miniDroid')
    exit 1
}

function Confirm-Choice($text) {
    [Windows.Forms.MessageBox]::Show($text, 'miniDroid', 'YesNo') -eq 'Yes'
}

# Quote with ' inside the command, never ": Windows PowerShell drops those on the way to adb.
function Invoke-Phone([string]$command) {
    if ($script:ahead -and $script:ahead.ContainsKey($command)) { return $script:ahead[$command] }
    (& $script:adb -s $script:phone shell $command | Out-String).Trim()
}

# Every call to the phone takes 0.1 to 0.2 seconds, however small. This runs many read-only commands in one call and
# keeps the answers, which Invoke-Phone then gives when it is asked for the same command. Commands that aren't
# listed still work, only slower. Answers that a session changes must be dropped with Clear-Ahead.
function Read-Ahead([string[]]$commands) {
    $script:ahead = $null
    $mark = '--miniDroid--'
    $answers = (Invoke-Phone (($commands | ForEach-Object { "$_; echo; echo $mark" }) -join '; ')) -split $mark
    if ($answers.Count -le $commands.Count - 1) { return }   # the phone went away
    $script:ahead = @{}
    for ($i = 0; $i -lt $commands.Count; $i++) { $script:ahead[$commands[$i]] = $answers[$i].Trim() }
}

function Clear-Ahead([string[]]$commands) {
    if (-not $commands) { $script:ahead = $null }
    elseif ($script:ahead) { foreach ($c in $commands) { $script:ahead.Remove($c) } }
}

function Install-Scrcpy {
    if (Test-Path "$scrcpyDir\scrcpy.exe") { return }
    Show-Progress "Downloading scrcpy $scrcpyVersion..."
    $zip = "$PSScriptRoot\scrcpy-download.zip"
    try {
        [Net.ServicePointManager]::SecurityProtocol = 'Tls12'
        $ProgressPreference = 'SilentlyContinue'
        Invoke-WebRequest "https://github.com/Genymobile/scrcpy/releases/download/v$scrcpyVersion/scrcpy-win64-v$scrcpyVersion.zip" -OutFile $zip -UseBasicParsing -ErrorAction Stop
        if ((Get-FileHash $zip -Algorithm SHA256).Hash -ne $scrcpySha256) { throw 'the downloaded file failed its safety check' }
        Expand-Archive $zip "$PSScriptRoot\scrcpy" -Force -ErrorAction Stop
    }
    catch { Stop-WithMessage "Could not download scrcpy: $($_.Exception.Message)" }
    finally { Remove-Item $zip -ErrorAction SilentlyContinue }
}

function Get-Phones {
    $all = @(& $adb devices -l 2>$null | ForEach-Object {
        if ($_ -match '^(\S+)\s+(device|unauthorized|offline|authorizing|connecting)\b(.*)$') {
            $id = $Matches[1]; $state = $Matches[2]
            $model = if ($Matches[3] -match 'model:(\S+)') { $Matches[1] -replace '_', ' ' }
            [pscustomobject]@{ Model = $model; Serial = $id; State = $state }
        }
    })
    if ($Serial) { $all = @($all | Where-Object Serial -eq $Serial) }
    $all
}

# Picks the phone, waiting for one to be plugged in and to allow this PC.
function Select-Phone {
    & $adb start-server 2>$null
    $offline = 0
    while (-not ($ready = @(($all = @(Get-Phones)) | Where-Object State -eq 'device'))) {
        # A phone that was just plugged in is "offline" for a moment. If it stays so, only replugging helps.
        $offline = if ($all | Where-Object State -eq 'offline') { $offline + 1 } else { 0 }
        Show-Waiting $(if ($all | Where-Object State -eq 'unauthorized') {
            "Almost there. Unlock the phone and tap Allow on 'Allow USB debugging?'.`n`nTick 'Always allow from this computer' so it won't ask again."
        } elseif ($offline -gt 8) {
            "The phone is connected but isn't answering.`n`nUnplug the cable and plug it in again. If that doesn't help, try another USB port or cable."
        } elseif ($all) { 'Connecting to the phone...' }
        else {
            "Plug the phone into this PC with a USB data cable. miniDroid then starts by itself.`n`nAlready plugged in? Check that USB debugging is on (Settings > Developer options), or try another cable."
        })
        for ($i = 0; $i -lt 10 -and -not $script:cancelled; $i++) { [Windows.Forms.Application]::DoEvents(); Start-Sleep -Milliseconds 100 }
        if ($script:cancelled) { exit 0 }
    }
    if ($script:waiting) { Hide-Waiting; Show-Progress 'Phone found...' }
    if ($ready.Count -eq 1) { return $ready[0].Serial }
    $pick = $ready | Out-GridView -Title 'miniDroid: choose a phone' -OutputMode Single
    if (-not $pick) { exit 0 }
    $pick.Serial
}

function Get-StateFile($extension = 'json') {
    "$PSScriptRoot\state\$($script:phone -replace '[^\w.-]', '_').$extension"
}

# The navigation and accessibility settings a session changes (see Start-DesktopNavigation).
function Get-NavigationState {
    @{
        nav    = Invoke-Phone 'settings get secure navigation_mode'    # 0 three buttons, 1 two, 2 gestures
        policy = Invoke-Phone 'settings get global policy_control'
        access = Invoke-Phone 'settings get secure accessibility_enabled'
    }
}

# Remembers the phone's own setup. An existing file means the last session never
# finished restoring, so it still holds the real originals and must be kept.
function Save-PhoneState {
    $file = Get-StateFile
    if (Test-Path $file) {
        # A file left by 1.3 or older has no navigation settings. Those versions never changed them,
        # so the phone's current ones are the originals; without them they wouldn't be put back.
        $saved = Get-Content $file -Raw | ConvertFrom-Json
        if ($null -eq $saved.nav) {
            $state = @{}
            $saved.PSObject.Properties | ForEach-Object { $state[$_.Name] = $_.Value }
            $state += Get-NavigationState
            $state | ConvertTo-Json | Out-File $file -Encoding ascii
        }
        return
    }
    $homeApp = (Invoke-Phone 'cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME') -split '\r?\n' | Select-Object -Last 1
    $wmSize = Invoke-Phone 'wm size'; $wmDensity = Invoke-Phone 'wm density'
    $state = @{
        home    = if ($homeApp -match '^[\w.]+/[\w.$]+$' -and $homeApp -notlike "$app/*" -and $homeApp -notlike 'android/*') { $homeApp } else { '' }
        ime     = Invoke-Phone 'settings get secure default_input_method'
        size    = if ($wmSize -match 'Override size: (\d+x\d+)') { $Matches[1] } else { 'reset' }
        density = if ($wmDensity -match 'Override density: (\d+)') { $Matches[1] } else { 'reset' }
    }
    $state += Get-NavigationState
    New-Item -ItemType Directory -Force (Split-Path $file) | Out-Null
    $state | ConvertTo-Json | Out-File $file -Encoding ascii
}

# The phone's own launcher, for when no default was saved.
function Find-Launcher {
    foreach ($line in (Invoke-Phone 'cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME') -split '\r?\n') {
        $name = $line.Trim()
        if ($name -match '^[\w.]+/[\w.$]+$' -and $name -notlike "$app/*" -and $name -notlike 'com.android.settings/*') { return $name }
    }
    # Android 5 and 6 have no 'cmd'. There the home screen is the first app in Android's list of the home stack (#0).
    if ((Invoke-Phone 'dumpsys activity activities') -match '(?s)Stack #0:.*?ActivityRecord\{\S+ u\d+ ([\w.]+/[\w.$]+)') {
        if ($Matches[1] -notlike "$app/*") { return $Matches[1] }
    }
}

# What to put back: the saved originals, or the phone's own defaults where nothing was saved.
# Every value is checked, because it goes into commands run on the phone.
function Get-RestoreTarget {
    $file = Get-StateFile
    $state = if (Test-Path $file) { Get-Content $file -Raw | ConvertFrom-Json }
    [pscustomobject]@{
        Ime      = if ($state.ime -match '^[\w.]+/[\w.$]+$') { $state.ime } else { '' }
        Launcher = if ($state.home -match '^[\w.]+/[\w.$]+$') { $state.home } else { Find-Launcher }
        Size     = if ($state.size -match '^(\d+x\d+|reset)$') { $state.size } else { 'reset' }
        Density  = if ($state.density -match '^(\d+|reset)$') { $state.density } else { 'reset' }
        Nav      = if ($state.nav -match '^[012]$') { $state.nav } else { '' }
        Policy   = if ($state.policy -match '^[\w.=*,:-]+$' -and $state.policy -notin 'null', $hideNav) { $state.policy } else { '' }
        Access   = if ($state.access -match '^[01]$') { $state.access } else { '' }
    }
}

# The accessibility services the person uses, without miniDroid's.
function Get-OtherAccessibilityServices([string]$list) {
    @(($list -split ':') | Where-Object { $_ -match '^[\w.]+/[\w.$]+$' -and $_ -notlike "$app/*" })
}

# For a session the desktop gets the whole screen: Android's own back, home and recents bar is hidden
# and the dock's buttons do its job. Android 11 and newer switch to gesture navigation for that (it
# leaves only a thin handle); older versions hide the bar with an "immersive" setting.
function Start-DesktopNavigation([int]$sdk) {
    $steps = @()
    if ($sdk -ge 30) {
        if ((Invoke-Phone 'cmd overlay list android') -match "(?m)$([regex]::Escape("$navOverlay.gestural"))\s*$") {
            $steps += "cmd overlay enable-exclusive --category $navOverlay.gestural"
        }
    }
    else { $steps += "settings put global policy_control '$hideNav'" }
    $others = Get-OtherAccessibilityServices (Invoke-Phone 'settings get secure enabled_accessibility_services')
    $steps += "settings put secure enabled_accessibility_services '$((@($others) + $dockButtons) -join ':')'; settings put secure accessibility_enabled 1"
    [void](Invoke-Phone ($steps -join '; '))
}

# The commands that put back the navigation bar and the accessibility settings as they were before the session.
function Get-NavigationSteps($to) {
    $list = Invoke-Phone 'settings get secure enabled_accessibility_services'
    $others = Get-OtherAccessibilityServices $list
    if ($list -like "*$app/*") {
        if ($others) { "settings put secure enabled_accessibility_services '$($others -join ':')'" } else { 'settings delete secure enabled_accessibility_services' }
    }
    if ($to.Access) { "settings put secure accessibility_enabled $($to.Access)" }
    if ($to.Nav -and (Invoke-Phone 'settings get secure navigation_mode') -ne $to.Nav) {
        "cmd overlay enable-exclusive --category $navOverlay.$($navModes[$to.Nav])"
    }
    if ((Invoke-Phone 'settings get global policy_control') -eq $hideNav) {
        if ($to.Policy) { "settings put global policy_control '$($to.Policy)'" } else { 'settings delete global policy_control' }
    }
}

function Restore-Phone {
    $file = Get-StateFile
    Read-Ahead 'am stack list', 'settings get secure enabled_accessibility_services', 'settings get secure navigation_mode',
        'settings get global policy_control', "getprop $hideOldAppWarning", 'getprop ro.build.version.sdk'
    $to = Get-RestoreTarget
    $steps = @()

    # Close floating windows; they would be stuck off-screen on the phone's own display.
    $id = $null
    foreach ($line in (Invoke-Phone 'am stack list') -split '\r?\n') {
        if ($line -match '^(?:Root)?(?:Stack|Task) id=(\d+)') { $id = $Matches[1] }
        elseif ($id -and $line -match 'mWindowingMode=freeform') { $steps += "am stack remove $id"; $id = $null }
    }

    $steps += @(Get-NavigationSteps $to)
    if ($to.Ime) { $steps += "ime set '$($to.Ime)'" }
    $steps += "ime disable $deskIme"
    # Android 5 to 7 kept their own home screen (see Start-Desktop).
    if ($to.Launcher -and [int](Invoke-Phone 'getprop ro.build.version.sdk') -ge 26) { $steps += "cmd package set-home-activity '$($to.Launcher)'" }
    $steps += "wm size $($to.Size)", "wm density $($to.Density)"
    # A launcher that was running keeps the desktop's sideways layout (icons down one side), so start it afresh.
    # If it was on screen, Android reopens it by itself; pressing Home as well can crash it while it loads.
    $goHome = 'input keyevent KEYCODE_HOME'
    if ($to.Launcher) {
        $package = ($to.Launcher -split '/')[0]
        $goHome = "am force-stop $package; sleep 1; dumpsys activity activities | grep 'ResumedActivity.*$package/' >/dev/null || $goHome"
    }
    $steps += $goHome, 'sleep 1', "am force-stop $app", "pm revoke $app $secureSettings"
    # Only now that the desktop is gone, or closing it would bring the warning up.
    if ((Invoke-Phone "getprop $hideOldAppWarning") -eq '1') { $steps += "setprop $hideOldAppWarning 0" }
    Clear-Ahead
    [void](Invoke-Phone ($steps -join '; '))

    # Keep the saved state if the phone was unplugged, so Restore can finish the job later.
    if ((& $adb -s $phone get-state 2>$null) -eq 'device') { Remove-Item $file -ErrorAction SilentlyContinue }
}

# After a cable pull the phone puts most things back itself, but only the PC can switch the navigation
# buttons back. So wait quietly, for up to two hours, and finish the job when the phone is plugged in again.
function Wait-ForPhone {
    $lock.ReleaseMutex()   # a new session may start meanwhile, and will do the restoring when it ends
    for ($i = 0; $i -lt 1440; $i++) {
        Start-Sleep 5
        if ((& $adb -s $phone get-state 2>$null) -ne 'device') { continue }
        if ((Invoke-Phone 'getprop sys.boot_completed') -ne '1') { continue }
        try { $mine = $lock.WaitOne(0) } catch [Threading.AbandonedMutexException] { $mine = $true }
        if ($mine -and (Test-Path (Get-StateFile))) { Restore-Phone }
        return
    }
}

# The primary screen's real pixels. Screen.Bounds is scaled down on PCs that use display scaling
# (125%, 150%...), because Windows PowerShell doesn't declare itself DPI-aware, and a desktop made at
# that size would be stretched to fill the screen.
function Get-ScreenPixels {
    Add-Type -Namespace MiniDroid -Name Gdi -MemberDefinition @'
[DllImport("user32.dll")] public static extern IntPtr GetDC(IntPtr hwnd);
[DllImport("user32.dll")] public static extern int ReleaseDC(IntPtr hwnd, IntPtr dc);
[DllImport("gdi32.dll")] public static extern int GetDeviceCaps(IntPtr dc, int index);
'@
    $dc = [MiniDroid.Gdi]::GetDC([IntPtr]::Zero)
    try { $w = [MiniDroid.Gdi]::GetDeviceCaps($dc, 118); $h = [MiniDroid.Gdi]::GetDeviceCaps($dc, 117) }   # DESKTOPHORZRES, DESKTOPVERTRES
    finally { [void][MiniDroid.Gdi]::ReleaseDC([IntPtr]::Zero, $dc) }
    if ($w -gt 0 -and $h -gt 0) { return [pscustomobject]@{ Width = $w; Height = $h } }
    [Windows.Forms.Screen]::PrimaryScreen.Bounds
}

# Chooses the desktop's size: the PC screen's own pixels if the phone can manage them, because a smaller picture
# is stretched to fill the screen and looks soft. Three things can make it smaller:
#  - Android draws at most twice the phone's own width and height. A desktop is wide and a phone is tall, so a
#    low-resolution phone runs out of width first. Such a phone gets a tall screen turned on its side instead
#    ("Turned"; the app holds it there, see Sideways.java), which has room for the PC's size on almost any phone.
#  - Phones with little memory, as every open window needs room for its own pixels.
#  - 1920 pixels across, the most that every phone's video encoder can be expected to handle.
# Get-SharperSizes goes beyond this on phones that can.
function Select-DesktopSize([int]$phoneWidth, [int]$phoneHeight, [int]$pcWidth, [int]$pcHeight, [int]$memoryMB, [bool]$mayTurn = $true, [int]$align = 8) {
    $pixels = if ($memoryMB -ge 2700) { 1920 * 1200 } elseif ($memoryMB -ge 1400) { 1600 * 900 } else { 1366 * 768 }
    $pixels = [math]::Max($pixels, 1.3 * $phoneWidth * $phoneHeight)
    $most = (1, (1920 / $pcWidth), [math]::Sqrt($pixels / ($pcWidth * $pcHeight)) | Measure-Object -Minimum).Minimum
    $straight = ($most, (2 * $phoneWidth / $pcWidth), (2 * $phoneHeight / $pcHeight) | Measure-Object -Minimum).Minimum
    $turned = ($most, (2 * $phoneHeight / $pcWidth), (2 * $phoneWidth / $pcHeight) | Measure-Object -Minimum).Minimum
    $turn = $mayTurn -and $pcWidth -gt $pcHeight -and $turned -gt $straight
    $scale = if ($turn) { $turned } else { $straight }
    # Multiples of 8 (16 on some phones), because the video encoder needs them: any other size is resized on the
    # phone and again on the PC, which makes text and icons look soft.
    [pscustomobject]@{
        Width = [int][math]::Floor($pcWidth * $scale / $align + 0.001) * $align; Height = [int][math]::Floor($pcHeight * $scale / $align + 0.001) * $align; Turned = $turn
    }
}

# Sizes that look sharper than the usual one ($base), best first, for phones that may be strong enough:
#  - Up to a 1920-pixel-wide PC screen: exactly twice the size, which the PC shrinks to fit. Apps then load sharper
#    pictures, small text is smoother, and colours keep the detail that video normally halves. It has to be exactly
#    twice: anything in between blends the pixels unevenly.
#  - Wider PC screens: the screen's own size, or 2560 pixels across, instead of stretching 1920.
# The limits are about drawing speed and memory. Whether the video encoder can keep up is asked separately.
function Get-SharperSizes($base, [int]$phoneWidth, [int]$phoneHeight, [int]$pcWidth, [int]$pcHeight, [int]$memoryMB, [bool]$mayTurn, [int]$align = 8) {
    $sizes = @()
    if ($pcWidth -gt 1920) {
        foreach ($across in @($pcWidth, 2560) | Where-Object { $_ -le $pcWidth } | Select-Object -Unique) {
            $sizes += , @(([int][math]::Floor($across / $align) * $align), ([int][math]::Floor($pcHeight * $across / $pcWidth / $align + 0.001) * $align))
        }
    }
    elseif ($base.Width -gt $pcWidth - $align) { $sizes += , @((2 * $base.Width), (2 * $base.Height)) }
    foreach ($size in $sizes) {
        $w, $h = $size
        $times = $w * $h / ($phoneWidth * $phoneHeight)   # how much more it draws than for its own screen
        if ($w * $h -gt 4300000 -or -not (($memoryMB -ge 3500 -and $times -le 1.7) -or ($memoryMB -ge 2700 -and $times -le 1.15))) { continue }
        $straight = $w -le 2 * $phoneWidth -and $h -le 2 * $phoneHeight
        if (-not $straight -and -not ($mayTurn -and $w -gt $h -and $w -le 2 * $phoneHeight -and $h -le 2 * $phoneWidth)) { continue }
        [pscustomobject]@{ Width = $w; Height = $h; Turned = -not $straight; Sharper = $true }
    }
}

# Asks the miniDroid app which sizes the phone's video encoder can send 30 and 60 times a second (see
# VideoSizes.java), and what number its widths and heights must be a multiple of.
function Get-VideoSizes([string[]]$sizes) {
    $answer = Invoke-Phone "am broadcast -f 32 -n $app/.VideoSizes --es sizes '$($sizes -join ',')'"
    if ($answer -match 'align=(\d+) ok=([\dx,]*) ok60=([\dx,]*)') {
        return [pscustomobject]@{ Align = [math]::Max(8, [int]$Matches[1]); Sizes = @($Matches[2] -split ','); Sizes60 = @($Matches[3] -split ',') }
    }
    [pscustomobject]@{ Align = 8; Sizes = @(); Sizes60 = @() }
}

# A sharper size is given up for good on a phone that can't keep up with it: at once if the video encoder failed,
# or after two sessions in which an app was slow. A system update gives it another chance, and so does deleting the file.
function Get-Strikes {
    $file = Get-StateFile 'sharper.txt'
    if (-not (Test-Path $file)) { return 0 }
    $strikes, $build = (Get-Content $file -Raw).Trim() -split ' ', 2
    if ($build -eq (Invoke-Phone 'getprop ro.build.fingerprint')) { [int]$strikes } else { 0 }
}

function Save-Strikes {
    if ((Invoke-Phone "logcat -d -s scrcpy | tail -n 60 | grep -cE 'Retrying with -m|video encoder constraints'") -match '^[1-9]') { $strikes = 2 }
    else {
        # Slow: one in ten frames of a well-used app took over 50 ms. Android's own parts are left out.
        $slow = $false; $name = ''; $frames = 0
        foreach ($line in (Invoke-Phone "dumpsys gfxinfo | grep -E 'Graphics info|Total frames|90th percentile'") -split '\r?\n') {
            if ($line -match '\[([^\]]+)\]') { $name = $Matches[1] }
            elseif ($line -match 'Total frames rendered: (\d+)') { $frames = [int]$Matches[1] }
            elseif ($line -match '90th percentile: (\d+)ms' -and $frames -ge 600 -and [int]$Matches[1] -gt 50 -and $name -notin 'system', 'com.android.systemui') { $slow = $true }
        }
        if (-not $slow) { return }
        $strikes = (Get-Strikes) + 1
    }
    "$strikes $(Invoke-Phone 'getprop ro.build.fingerprint')" | Out-File (Get-StateFile 'sharper.txt') -Encoding ascii
}

# Android 8 to 12 enlarge an app's pictures if it has none for exactly this density, unless the density is a little
# higher; then they shrink larger ones, which looks sharper. So go up to that point if it is within 7%.
function Get-SharpDensity([int]$density, [int]$sdk) {
    if ($sdk -ge 33) { return $density }   # newer versions already prefer the larger pictures
    foreach ($pair in (120, 160), (160, 240), (240, 320), (320, 480), (480, 640)) {
        $low, $high = $pair
        $point = [int][math]::Ceiling((-$high + [math]::Sqrt($high * $high + 8.0 * $low * $high)) / 2)
        if ($density -gt $low -and $density -lt $point -and $point -le 1.07 * $density) { return $point }
    }
    $density
}

function Get-DesktopSize([bool]$mayTurn = $true) {
    if ((Invoke-Phone 'wm size') -notmatch 'Physical size: (\d+)x(\d+)') { Stop-WithMessage 'Could not read the phone''s screen size.' }
    $pw = [int]$Matches[1]; $ph = [int]$Matches[2]
    if ($Size) {
        $w, $h = $Size -split 'x' | ForEach-Object { [int]$_ }
        # Android quietly shrinks anything outside these limits, which would look like a refusal later.
        $straight = $w -le 2 * $pw -and $h -le 2 * $ph
        $turned = $mayTurn -and $w -ge $h -and $w -le 2 * $ph -and $h -le 2 * $pw
        if ($w -lt 200 -or $h -lt 200 -or -not ($straight -or $turned)) {
            $long = 2 * [math]::Max($pw, $ph); $short = 2 * [math]::Min($pw, $ph)
            Stop-WithMessage "This phone can't use the size $Size.`n`nChoose a size from 200x200 up to ${long}x${short}."
        }
        $desk = [pscustomobject]@{ Width = $w; Height = $h; Turned = -not $straight }
    }
    else {
        $screen = Get-ScreenPixels
        $memory = if ((Invoke-Phone 'cat /proc/meminfo') -match 'MemTotal:\s+(\d+)') { [int]($Matches[1] / 1024) } else { 0 }
        # Most encoders need multiples of 8 or less, so ask about those sizes straight away, and again only if not.
        $align = 8; $video = $null; $asked = 0
        do {
            if ($video) { $align = $video.Align }
            $desk = Select-DesktopSize $pw $ph $screen.Width $screen.Height $memory $mayTurn $align
            $sharper = @(Get-SharperSizes $desk $pw $ph $screen.Width $screen.Height $memory $mayTurn $align)
            $video = Get-VideoSizes (@($desk) + $sharper | ForEach-Object { "$($_.Width)x$($_.Height)" })
        } while ($video.Align -ne $align -and ++$asked -lt 2)
        # Smoother movement where it costs little: at the usual size, on phones with memory to spare.
        if ($memory -ge 2700 -and "$($desk.Width)x$($desk.Height)" -in $video.Sizes60) { $desk | Add-Member Fps 60 }
        if ($sharper -and -not $Smooth -and (Invoke-Phone 'getprop ro.config.low_ram') -ne 'true' -and (Get-Strikes) -lt 2) {
            $can = $video.Sizes
            $best = $sharper | Where-Object { "$($_.Width)x$($_.Height)" -in $can } | Select-Object -First 1
            if ($best) { $desk = $best }
        }
    }
    $desk | Add-Member Size $(if ($desk.Turned) { "$($desk.Height)x$($desk.Width)" } else { "$($desk.Width)x$($desk.Height)" })
    $density = [int][math]::Round([math]::Max(72, $desk.Height * 0.23 * $TextScale))
    $desk | Add-Member Density (Get-SharpDensity $density ([int](Invoke-Phone 'getprop ro.build.version.sdk')))
    $desk
}

# Whether the phone's screen is now wider than tall, waiting a few seconds for it to turn.
function Test-Sideways {
    $size = "dumpsys window displays | grep -m1 -oE 'cur=[0-9]+x[0-9]+'"
    for ($i = 0; $i -lt 10; $i++) {
        if ((Invoke-Phone $size) -match 'cur=(\d+)x(\d+)' -and [int]$Matches[1] -gt [int]$Matches[2]) { return $true }
        Start-Sleep -Milliseconds 500
    }
    $false
}

# Floating windows are switched on by two developer settings that many Android versions only read at startup.
function Enable-FloatingWindows {
    Hide-Progress
    $off = @($freeformKeys | Where-Object { (Invoke-Phone "settings get global $_") -ne '1' })
    # Note which of these miniDroid turns on, so -Uninstall leaves alone any the person had on already.
    # Phones first set up by an older miniDroid have no note, and -Uninstall turns both off for them.
    $note = Get-StateFile 'freeform.txt'
    if (-not (Test-Path $note) -and -not (Invoke-Phone "pm path $app")) {
        New-Item -ItemType Directory -Force (Split-Path $note) | Out-Null
        New-Item -ItemType File $note | Out-Null
    }
    if (-not $off) { return }
    Clear-Ahead
    if (-not (Confirm-Choice "First-time setup: miniDroid needs to turn on two developer settings for floating windows, then restart the phone once.`n`nSave anything open on the phone. Continue?")) { exit 0 }
    foreach ($k in $off) { [void](Invoke-Phone "settings put global $k 1") }
    if ((Invoke-Phone "settings get global $($off[0])") -ne '1') {
        Stop-WithMessage "The phone refused the change.`n`nOn Xiaomi, Redmi and POCO phones, also turn on 'USB debugging (Security settings)' in Developer options."
    }
    if (Test-Path $note) { Add-Content $note $off }
    Show-Progress 'Restarting the phone. This can take a few minutes...'
    & $adb -s $phone reboot
    Start-Sleep 15
    $booted = $false
    for ($i = 0; $i -lt 100; $i++) {
        if ((& $adb -s $phone shell getprop sys.boot_completed 2>$null) -eq '1') { $booted = $true; break }
        Start-Sleep 3
    }
    if (-not $booted) { Stop-WithMessage "The phone hasn't finished restarting.`n`nWhen it has, unlock it and start miniDroid again." }
    Start-Sleep 10
    Hide-Progress
    [void][Windows.Forms.MessageBox]::Show('Unlock the phone, then click OK.', 'miniDroid')
}

function Install-App {
    if ((Invoke-Phone "dumpsys package $app") -match 'versionCode=(\d+)' -and [int]$Matches[1] -eq $appVersion) {
        # Builds made between releases share a version number, so compare the files too.
        if (-not (Test-Path $apk)) { return }
        $onPhone = (Invoke-Phone $apkHash) -split '\s' | Select-Object -First 1
        $kind = if ($onPhone.Length -eq 32) { 'MD5' } else { 'SHA256' }
        if ($onPhone -eq (Get-FileHash $apk -Algorithm $kind).Hash) { return }
    }
    if (-not (Test-Path $apk)) { Stop-WithMessage "app\miniDroid.apk is missing.`n`nDownload a release, or build it with app\build.ps1." }
    Clear-Ahead
    $result = & $adb -s $phone install -r $apk 2>&1 | Out-String
    # An app signed with a different key (someone's own build) can't be updated, only replaced.
    if ($result -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE|signatures do not match') {
        Hide-Progress
        if (-not (Confirm-Choice "The miniDroid app on the phone comes from a different build, so it can't be updated.`n`nRemove it and install this one?")) { exit 0 }
        Show-Progress 'Installing the miniDroid app...'
        & $adb -s $phone uninstall $app | Out-Null
        $result = & $adb -s $phone install $apk 2>&1 | Out-String
    }
    if ($result -notmatch 'Success') { Stop-WithMessage "Could not install the miniDroid app on the phone.`n`n$($result.Trim())" }
}

# Any controller Windows knows (cable, Bluetooth, or a Wi-Fi app such as MONECT) appears on the phone as a real
# one, also when it is connected during the session. False if the phone can't have controllers added to it.
function Enable-Controllers {
    $env:SCRCPY_SERVER_PATH = $null
    if ((Invoke-Phone 'test -w /dev/uhid && echo yes') -ne 'yes') { return $false }
    if ((Invoke-Phone 'uname -r') -notmatch '^(\d+)\.(\d+)') { return $false }
    if ([version]"$($Matches[1]).$($Matches[2])" -ge [version]'3.15') { return $true }

    # On older Linux kernels scrcpy's way of adding a controller fails and ends the session. For those phones,
    # make a copy of scrcpy's phone part with app\oldphones in front: Android uses the first class of a name.
    $ours = "$PSScriptRoot\app\oldphones.dex"
    $server = "$scrcpyDir\scrcpy-server-oldphones"
    if (-not (Test-Path $ours)) { return $false }
    try {
        if (-not (Test-Path $server) -or (Get-Item $server).LastWriteTime -lt (Get-Item $ours).LastWriteTime) {
            Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
            $temp = "$server.tmp"
            Copy-Item "$scrcpyDir\scrcpy-server" $temp -Force -ErrorAction Stop
            $zip = [IO.Compression.ZipFile]::Open($temp, 'Update')
            try {
                $old = $zip.GetEntry('classes.dex')
                $bytes = New-Object IO.MemoryStream
                $from = $old.Open(); $from.CopyTo($bytes); $from.Close()
                $old.Delete()
                foreach ($part in @{ Name = 'classes.dex'; Data = [IO.File]::ReadAllBytes($ours) }, @{ Name = 'classes2.dex'; Data = $bytes.ToArray() }) {
                    $to = $zip.CreateEntry($part.Name).Open(); $to.Write($part.Data, 0, $part.Data.Length); $to.Close()
                }
            }
            finally { $zip.Dispose() }
            Move-Item $temp $server -Force -ErrorAction Stop
            (Get-Item $server).LastWriteTime = Get-Date
        }
        $env:SCRCPY_SERVER_PATH = $server
        $true
    }
    catch { $false }   # the desktop still works without controllers
}

function Start-Desktop {
    Show-Progress 'Starting the desktop...'
    Read-Ahead (@('getprop ro.build.version.sdk', 'getprop ro.config.low_ram', 'getprop ro.build.fingerprint', 'wm size', 'wm density',
        'cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME',
        'settings get secure default_input_method', 'settings get secure navigation_mode', 'settings get global policy_control',
        'settings get secure accessibility_enabled', 'settings get secure enabled_accessibility_services', 'cmd overlay list android',
        "pm path $app", "dumpsys package $app", $apkHash, 'cat /proc/meminfo',
        'test -w /dev/uhid && echo yes', 'uname -r', 'date +%s', 'dumpsys power | grep mWakefulness=') + ($freeformKeys | ForEach-Object { "settings get global $_" }))
    $sdk = [int](Invoke-Phone 'getprop ro.build.version.sdk')
    if ($sdk -lt 21) { Stop-WithMessage 'miniDroid needs Android 5.0 or newer.' }
    if ($sdk -ge 24) { Enable-FloatingWindows }   # Android 5 and 6 have no floating windows: apps fill the screen
    Show-Progress 'Starting the desktop...'
    Save-PhoneState   # before installing: a second home app makes Android forget the default one
    try {
        Install-App
        $desk = Get-DesktopSize   # asks the app
        # A badly wrong phone clock breaks secure websites, so copy this PC's time.
        $now = [DateTimeOffset]::UtcNow
        $phoneTime = 0L
        if ([long]::TryParse((Invoke-Phone 'date +%s'), [ref]$phoneTime) -and [math]::Abs($now.ToUnixTimeSeconds() - $phoneTime) -gt 3600) {
            [void](Invoke-Phone "cmd alarm set-time $($now.ToUnixTimeMilliseconds())")
        }
        # Android 14 and newer cover the desktop with a warning that the app was built for an older version (on
        # purpose, see app\AndroidManifest.xml). Turned back on when the session ends.
        if ($sdk -ge 34) { [void](Invoke-Phone "setprop $hideOldAppWarning 1") }
        # If the cable comes out, the app resets the screen size itself, which needs this permission until the session ends.
        Clear-Ahead 'wm size', 'wm density'
        # Pressing a key takes over a second on some phones, so not when the screen is on already.
        $wake = if ((Invoke-Phone 'dumpsys power | grep mWakefulness=') -match 'Awake') { '' } else { 'input keyevent KEYCODE_WAKEUP;' }
        $sizeNow = Invoke-Phone "pm grant $app $secureSettings; appops set $app SYSTEM_ALERT_WINDOW allow; $wake wm dismiss-keyguard; wm size $($desk.Size); wm density $($desk.Density); wm size"
        if ($sizeNow -notmatch "Override size: $($desk.Size)") {
            Stop-WithMessage "The phone refused the desktop screen size.`n`nOn Xiaomi, Redmi and POCO phones, turn on 'USB debugging (Security settings)' in Developer options."
        }
        # Starting the desktop switches its home-screen role back on, if a cable pulled last time switched it off.
        # (Waiting with "am start -W" can hang, so the loop waits up to 5 seconds for the role instead.)
        # Android 5 and 6 hold the desktop sideways too, or an app made for upright use would turn the whole screen.
        $sideways = "$($desk.Turned -or $sdk -lt 24)".ToLower()
        if ($sdk -ge 26) {
            $homes = 'cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME'
            [void](Invoke-Phone "am start -n $deskActivity --ez sideways $sideways; for i in 1 2 3 4 5 6 7 8 9 10; do $homes | grep -q '$deskHome' && break; sleep 0.5; done; cmd package set-home-activity $deskHome; ime enable $deskIme; ime set $deskIme")
            # Open the desktop as the home screen, which replaces the copy started above. Without this, the Home
            # button would open a second desktop. Skipped if the phone kept its own home screen.
            $homeIntent = '-a android.intent.action.MAIN -c android.intent.category.HOME'
            [void](Invoke-Phone "cmd package resolve-activity --brief $homeIntent | grep -q '$deskHome' && am start $homeIntent")
        }
        # Android 5 to 7 can't be told which home screen to use, so the desktop stays an ordinary app, which the
        # app brings back when the phone's own home screen opens (see NavService.java).
        else { [void](Invoke-Phone "am start -n $deskActivity --ez sideways $sideways; ime enable $deskIme; ime set $deskIme") }
        # Some phones may refuse to turn the screen. They get the largest size that doesn't need it.
        if ($desk.Turned -and -not (Test-Sideways)) {
            $desk = Get-DesktopSize $false
            [void](Invoke-Phone "wm size $($desk.Size); wm density $($desk.Density)")
        }
        Start-DesktopNavigation $sdk

        $slow = (Invoke-Phone 'getprop ro.config.low_ram') -eq 'true'
        # Too low a bit rate smears icon edges and small text, and a larger picture needs more. Phones with
        # little memory get a lighter stream.
        $perMillion = if ($slow) { 6 } else { 8 }
        $fps = if ($desk.Fps) { $desk.Fps } else { 30 }
        if ($fps -gt 30) { $perMillion *= 1.5 }
        $bitRate = "$([int][math]::Max($perMillion, [math]::Ceiling($perMillion * $desk.Width * $desk.Height / 1e6)))M"
        $opts = @("--serial=$phone", '--window-title=miniDroid', '--stay-awake', '--turn-screen-off', "--max-fps=$fps", "--video-bit-rate=$bitRate")
        if ($sdk -lt 30 -or $slow) { $opts += '--no-audio' }   # sound forwarding needs Android 11 and some spare power
        if (-not $Windowed) { $opts += '--fullscreen' }
        if (Enable-Controllers) { $opts += '--gamepad=uhid' }
        Hide-Progress
        # Android 11 lets scrcpy capture sound only while the phone is unlocked, so ask until it is, or go without sound.
        $locked = "dumpsys window | grep -cE 'isKeyguardShowing=true|mShowingLockscreen=true|isStatusBarKeyguard=true'"
        while ($sdk -eq 30 -and $opts -notcontains '--no-audio' -and [int](Invoke-Phone $locked) -gt 0) {
            $answer = [Windows.Forms.MessageBox]::Show("The phone is locked. Unlock it so its sound can play on this PC, then click OK.`n`nClick Cancel to start without sound.", 'miniDroid', 'OKCancel')
            if ($answer -ne 'OK') { $opts += '--no-audio' }
        }
        # On Android 11 sound can only be captured while an app of adb's own is in front. scrcpy opens one, but gives up
        # after half a second, which is too short while the phone is busy with the desktop. So open it beforehand;
        # scrcpy closes it when the sound has started.
        if ($sdk -eq 30 -and $opts -notcontains '--no-audio') { [void](Invoke-Phone 'am start -n com.android.shell/.HeapDumpActivity') }
        & "$scrcpyDir\scrcpy.exe" $opts
        # scrcpy ends the whole session when sound capture fails, which happens on some phones.
        # If the phone is still connected, carry on without sound.
        if ($LASTEXITCODE -eq 1 -and $opts -notcontains '--no-audio' -and (& $adb -s $phone get-state 2>$null) -eq 'device') {
            & "$scrcpyDir\scrcpy.exe" ($opts + '--no-audio')
        }
        if ($desk.Sharper -and (& $adb -s $phone get-state 2>$null) -eq 'device') { Save-Strikes }
    }
    finally {
        Hide-Progress
        Restore-Phone
        if (Test-Path (Get-StateFile)) { Wait-ForPhone }   # still there: the cable came out
    }
}

function New-DesktopShortcut {
    $path = "$([Environment]::GetFolderPath('Desktop'))\miniDroid Desktop.lnk"
    $link = (New-Object -ComObject WScript.Shell).CreateShortcut($path)
    $link.TargetPath = "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe"
    $link.Arguments = "-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$PSScriptRoot\miniDroid.ps1`""
    $link.WorkingDirectory = $PSScriptRoot
    $link.IconLocation = "$PSScriptRoot\miniDroid.ico"
    $link.Save()
    Write-Host "Created $path"
}

# Two sessions at once would fight over the phone's settings. (Waits a moment, in case an earlier one is just restoring.)
$lock = New-Object Threading.Mutex $false, 'miniDroid-session'
try { $free = $lock.WaitOne(5000) } catch [Threading.AbandonedMutexException] { $free = $true }
if (-not $free) { Stop-WithMessage 'miniDroid is already starting or running.' }

Show-Progress 'Looking for the phone...'
Install-Scrcpy
if ($Shortcut) { New-DesktopShortcut; exit 0 }

# Prefer Android Studio's adb if there is one, so the two don't keep restarting each other's server.
$sdkAdb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
$adb = if (Test-Path $sdkAdb) { $sdkAdb } else { "$scrcpyDir\adb.exe" }
$env:ADB = $adb
$phone = Select-Phone
if ($Uninstall -or $Restore) { Hide-Progress }

if ($Uninstall) {
    if (-not (Confirm-Choice 'Remove miniDroid from the phone and put its settings back?')) { exit 0 }
    Restore-Phone
    & $adb -s $phone uninstall $app | Out-Null
    $note = Get-StateFile 'freeform.txt'
    $turnOff = if (Test-Path $note) { @(Get-Content $note | Where-Object { $_ -in $freeformKeys }) } else { $freeformKeys }
    if ($turnOff) { [void](Invoke-Phone (@($turnOff | ForEach-Object { "settings delete global $_" }) -join '; ')) }
    Remove-Item $note -ErrorAction SilentlyContinue
    [void][Windows.Forms.MessageBox]::Show('miniDroid has been removed from the phone. Restart it to finish.', 'miniDroid')
}
elseif ($Restore) { Restore-Phone }
else { Start-Desktop }
