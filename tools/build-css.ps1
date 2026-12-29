# Concatenates the authored CSS partials in build/css (in name order) into website/assets/styles.css.
# Run from the project root:  powershell -NoProfile -ExecutionPolicy Bypass -File tools\build-css.ps1
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$parts = Get-ChildItem (Join-Path $root "build\css\*.css") | Sort-Object Name
if (-not $parts) { throw "No CSS partials found in build\css" }
$text = ($parts | ForEach-Object { [System.IO.File]::ReadAllText($_.FullName).TrimEnd() }) -join "`n`n"
$out = Join-Path $root "website\assets\styles.css"
[System.IO.File]::WriteAllText($out, $text + "`n", (New-Object System.Text.UTF8Encoding($false)))
Write-Host ("Wrote {0} ({1:N0} bytes from {2} partials)" -f $out, (Get-Item $out).Length, $parts.Count)
