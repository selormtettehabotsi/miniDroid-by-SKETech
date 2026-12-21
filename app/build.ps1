# Rebuilds miniDroid.apk from source. Only needed if you change the app.
$sdk = @($env:ANDROID_HOME, "$env:LOCALAPPDATA\Android\Sdk") | Where-Object { $_ -and (Test-Path $_) } | Select-Object -First 1
if (-not $sdk) { throw 'Android SDK not found. Install Android Studio or set ANDROID_HOME.' }
function Get-Newest($folder, $pattern) {
    Get-ChildItem $folder -Directory | Where-Object Name -match $pattern | Sort-Object { [version](($_.Name -replace '^android-', '') + '.0') } | Select-Object -Last 1 -ExpandProperty FullName
}
$bt  = Get-Newest "$sdk\build-tools" '^\d+\.\d+\.\d+$'
$jar = "$(Get-Newest "$sdk\platforms" '^android-\d+(\.\d+)?$')\android.jar"
$jdk = @("$env:ProgramFiles\Android\Android Studio\jbr", $env:JAVA_HOME) | Where-Object { $_ -and (Test-Path "$_\bin\javac.exe") } | Select-Object -First 1
if (-not $jdk) { throw 'Java compiler not found. Install Android Studio or set JAVA_HOME.' }
$env:JAVA_HOME = $jdk
$env:PATH = "$jdk\bin;$env:PATH"
$here = $PSScriptRoot
$o = "$here\build"
function Assert-Ok($step) { if ($LASTEXITCODE -ne 0) { throw "$step failed" } }

if (Test-Path $o) { Remove-Item $o -Recurse -Force }
New-Item -ItemType Directory "$o\classes" | Out-Null
$src = @(Get-ChildItem "$here\src" -Recurse -Filter *.java | ForEach-Object FullName)

& "$bt\aapt2.exe" compile --dir "$here\res" -o "$o\res.zip"; Assert-Ok 'aapt2 compile'
& "$bt\aapt2.exe" link -I $jar --manifest "$here\AndroidManifest.xml" -o "$o\base.apk" --java "$o\gen" "$o\res.zip"; Assert-Ok 'aapt2'
$src += Get-ChildItem "$o\gen" -Recurse -Filter *.java | ForEach-Object FullName   # R.java, for the app's resources
& javac -nowarn -source 8 -target 8 -bootclasspath "$jar;$bt\core-lambda-stubs.jar" -d "$o\classes" $src; Assert-Ok 'javac'
& "$bt\d8.bat" --release --min-api 26 --lib $jar --output $o (Get-ChildItem "$o\classes" -Recurse -Filter *.class | ForEach-Object FullName); Assert-Ok 'd8'
Push-Location $o
& "$bt\aapt.exe" add base.apk classes.dex | Out-Null; $code = $LASTEXITCODE
Pop-Location
if ($code -ne 0) { throw 'adding classes.dex failed' }
& "$bt\zipalign.exe" -f 4 "$o\base.apk" "$o\aligned.apk"; Assert-Ok 'zipalign'

$ks = "$here\debug.keystore"   # local signing key for this hobby build
if (-not (Test-Path $ks)) {
    & keytool -genkeypair -keystore $ks -storepass android -keypass android -alias minidroid -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=miniDroid"; Assert-Ok 'keytool'
    Write-Warning "Created a new signing key at $ks. Back it up: phones that have an app signed with it can only be updated by apps signed with the same key."
}
& "$bt\apksigner.bat" sign --ks $ks --ks-pass pass:android --out "$here\miniDroid.apk" "$o\aligned.apk"; Assert-Ok 'apksigner'

# Controller support for phones with an old Linux kernel (see app\oldphones)
New-Item -ItemType Directory "$o\old", "$o\olddex" | Out-Null
& javac -nowarn -source 8 -target 8 -bootclasspath "$jar;$bt\core-lambda-stubs.jar" -d "$o\old" (Get-ChildItem "$here\oldphones" -Recurse -Filter *.java | ForEach-Object FullName); Assert-Ok 'javac'
& "$bt\d8.bat" --release --min-api 26 --lib $jar --classpath "$o\old" --output "$o\olddex" (Get-ChildItem "$o\old" -Recurse -Filter UhidManager*.class | ForEach-Object FullName); Assert-Ok 'd8'
Copy-Item "$o\olddex\classes.dex" "$here\oldphones.dex" -Force
Remove-Item $o -Recurse -Force
"Built $here\miniDroid.apk and oldphones.dex"
