<#
miniDroid - use an Android phone as a desktop on your PC.
Copyright (c) 2026 SKETech. MIT License.

  miniDroid.ps1              start the desktop
  miniDroid.ps1 -Windowed    start in a window instead of full screen
Options:
  -Serial <id>       which phone to use when several are connected (see "adb devices")
#>
[CmdletBinding()]
param(
    [switch]$Windowed,
    [string]$Serial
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

function Select-Phone {
    & $adb start-server 2>$null
    $all = @(& $adb devices -l | ForEach-Object {
        if ($_ -match '^(\S+)\s+(device|unauthorized|offline)\b(.*)$') {
            $id = $Matches[1]; $state = $Matches[2]
            $model = if ($Matches[3] -match 'model:(\S+)') { $Matches[1] -replace '_', ' ' }
            [pscustomobject]@{ Model = $model; Serial = $id; State = $state }
        }
    })
    if ($Serial) { $all = @($all | Where-Object Serial -eq $Serial) }
    if (-not $all) { Stop-WithMessage "No phone found.`n`nPlug it in with a USB data cable and check that USB debugging is on." }
    $ready = @($all | Where-Object State -eq 'device')
    if (-not $ready) { Stop-WithMessage "The phone hasn't allowed this PC yet.`n`nUnlock it, accept the USB debugging prompt, then try again." }
    if ($ready.Count -eq 1) { return $ready[0].Serial }
    $pick = $ready | Out-GridView -Title 'miniDroid: choose a phone' -OutputMode Single
    if (-not $pick) { exit 0 }
    $pick.Serial
}
