<#
miniDroid - use an Android phone as a desktop on your PC.
Copyright (c) 2026 SKETech. MIT License.

  miniDroid.ps1              start the desktop
  miniDroid.ps1 -Windowed    start in a window instead of full screen
#>
[CmdletBinding()]
param(
    [switch]$Windowed
)

$scrcpyVersion = '5.1'
$scrcpySha256  = 'c605b06a5875f54dcceecc499dcee0eca0e3102ecfacf738660c12dbcbdc78d4'
$app           = 'com.minidroid.desk'
$appVersion    = 2          # keep equal to versionCode in app/AndroidManifest.xml
$deskHome      = "$app/.DeskActivity"
$deskIme       = "$app/.LaptopKeyboard"
$apk           = "$PSScriptRoot\app\miniDroid.apk"
$scrcpyDir     = "$PSScriptRoot\scrcpy\scrcpy-win64-v$scrcpyVersion"

Add-Type -AssemblyName System.Windows.Forms

function Stop-WithMessage($text) {
    [void][Windows.Forms.MessageBox]::Show($text, 'miniDroid')
    exit 1
}

function Confirm-Choice($text) {
    [Windows.Forms.MessageBox]::Show($text, 'miniDroid', 'YesNo') -eq 'Yes'
}

function Invoke-Phone([string]$command) {
    (& $script:adb -s $script:phone shell $command | Out-String).Trim()
}

function Install-Scrcpy {
    if (Test-Path "$scrcpyDir\scrcpy.exe") { return }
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
