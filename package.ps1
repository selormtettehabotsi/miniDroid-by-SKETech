# Makes the zip that people download from the Releases page. Run app\build.ps1 first.
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$manifest = Get-Content "$root\app\AndroidManifest.xml" -Raw
if ($manifest -notmatch 'versionName="([^"]+)"') { throw 'versionName not found' }
$name = "miniDroid-$($Matches[1])"
if ($manifest -notmatch 'versionCode="(\d+)"') { throw 'versionCode not found' }
$code = $Matches[1]
# miniDroid.ps1 installs the app only when the phone's copy has a different version, so these must agree.
if ((Get-Content "$root\miniDroid.ps1" -Raw) -notmatch '\$appVersion\s*=\s*(\d+)' -or $Matches[1] -ne $code) {
    throw "Set `$appVersion in miniDroid.ps1 to $code, the versionCode in app\AndroidManifest.xml."
}
$stage = "$root\dist\$name"
if (Test-Path "$root\dist") { Remove-Item "$root\dist" -Recurse -Force }
New-Item -ItemType Directory "$stage\app" | Out-Null
Copy-Item "$root\miniDroid.ps1", "$root\miniDroid.cmd", "$root\miniDroid.ico", "$root\Restore phone.cmd", "$root\LICENSE", "$root\README.md" $stage
Copy-Item "$root\docs" $stage -Recurse
Copy-Item "$root\app\miniDroid.apk", "$root\app\oldphones.dex" "$stage\app"
Compress-Archive $stage "$root\dist\$name.zip"
Remove-Item $stage -Recurse -Force
"Created $root\dist\$name.zip"
