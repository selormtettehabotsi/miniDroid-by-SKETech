# Turns the design sources into the image files the project uses. Needs Microsoft Edge.
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot
$edge = @("${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe", "$env:ProgramFiles\Microsoft\Edge\Application\msedge.exe") | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $edge) { throw 'Microsoft Edge not found.' }
$work = Join-Path ([IO.Path]::GetTempPath()) "minidroid-render-$PID"
New-Item -ItemType Directory $work | Out-Null

function Export-Png($source, $out, $width, $height) {
    $url = ([Uri](Join-Path $PSScriptRoot $source)).AbsoluteUri
    New-Item -ItemType Directory -Force (Split-Path $out) | Out-Null
    if (Test-Path $out) { Remove-Item $out }
    Start-Process $edge -Wait -ArgumentList '--headless', '--disable-gpu', '--hide-scrollbars', "--user-data-dir=`"$work\edge`"", '--default-background-color=00000000', '--virtual-time-budget=8000', "--window-size=$width,$height", "--screenshot=`"$out`"", "`"$url`""
    if (-not (Test-Path $out)) { throw "$out was not created" }
    "Created $out"
}

# A Windows .ico file is a small header followed by one PNG per size.
function Export-Ico($png, $out, [int[]]$sizes) {
    Add-Type -AssemblyName System.Drawing
    $source = [Drawing.Image]::FromFile($png)
    $images = foreach ($s in $sizes) {
        $bitmap = New-Object Drawing.Bitmap $s, $s
        $g = [Drawing.Graphics]::FromImage($bitmap)
        $g.InterpolationMode = 'HighQualityBicubic'; $g.PixelOffsetMode = 'HighQuality'
        $g.DrawImage($source, 0, 0, $s, $s)
        $stream = New-Object IO.MemoryStream
        $bitmap.Save($stream, [Drawing.Imaging.ImageFormat]::Png)
        $g.Dispose(); $bitmap.Dispose()
        , $stream.ToArray()
    }
    $source.Dispose()
    $w = New-Object IO.BinaryWriter ([IO.File]::Create($out))
    $w.Write([uint16]0); $w.Write([uint16]1); $w.Write([uint16]$sizes.Count)
    $offset = 6 + 16 * $sizes.Count
    for ($i = 0; $i -lt $sizes.Count; $i++) {
        $w.Write([byte]($sizes[$i] % 256)); $w.Write([byte]($sizes[$i] % 256))   # 0 means 256
        $w.Write([uint16]0); $w.Write([uint16]1); $w.Write([uint16]32)
        $w.Write([uint32]$images[$i].Length); $w.Write([uint32]$offset)
        $offset += $images[$i].Length
    }
    foreach ($image in $images) { $w.Write([byte[]]$image) }
    $w.Close()
    "Created $out"
}

try {
    Export-Png 'icon.svg' "$root\docs\icon.png" 1024 1024
    Export-Png 'banner.html' "$root\docs\banner.png" 1280 640
    Export-Png 'icon-foreground.svg' "$root\app\res\drawable-xxxhdpi\icon_foreground.png" 432 432
    Export-Ico "$root\docs\icon.png" "$root\miniDroid.ico" 16, 24, 32, 48, 64, 256
}
finally { Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue }
