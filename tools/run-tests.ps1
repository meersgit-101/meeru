# Meeru desktop logic tests (no Android device needed).
# Compiles pure-logic sources against android.jar and runs tools/LogicTests.java,
# then (if Node + jsqr are available) decodes the generated QR matrices with jsQR.
$ErrorActionPreference = "Continue"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
$jdk = "C:\Users\Shahmeer\AppData\Local\opencode-tools\jdk-17\bin"
$androidJar = "C:\Users\Shahmeer\AppData\Local\Android\Sdk\platforms\android-34\android.jar"
$src = "app\src\main\java\com\carlauncher\home"
$out = "build\testclasses"
Remove-Item -Recurse -Force $out -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $out | Out-Null
$files = @(
  "tools\LogicTests.java",
  "$src\core\Cities.java", "$src\core\DayNightManager.java", "$src\core\Theme.java",
  "$src\core\Vehicle.java", "$src\core\VehicleLibrary.java", "$src\core\Ui.java",
  "$src\core\WidgetCatalog.java", "$src\core\RitualText.java", "$src\core\CropMath.java",
  "$src\core\BrandLogos.java", "$src\core\LightSpots.java", "$src\core\TripMath.java", "$src\core\VisualizerMath.java",
  "$src\obd\ObdManager.java", "$src\obd\ObdData.java", "$src\obd\DtcDatabase.java",
  "$src\services\QrCode.java", "$src\services\Activation.java", "$src\services\ResultCard.java",
  "$src\services\ShareProvider.java", "$src\services\TransferServer.java"
)
$compileOut = & "$jdk\javac.exe" -encoding UTF-8 -nowarn -cp $androidJar -d $out @files 2>&1 | ForEach-Object { "$_" }
$compileExit = $LASTEXITCODE
$compileOut | Where-Object { $_ -match "error" }
if ($compileExit -ne 0) { exit 1 }
& "$jdk\java.exe" -cp "$out;$androidJar" LogicTests "tools\qr_out"
$javaExit = $LASTEXITCODE

$node = "C:\Program Files\nodejs\node.exe"
if ((Test-Path $node) -and (Test-Path "tools\qr_out\verify.js") -and (Test-Path "tools\node_modules\jsqr")) {
  & $node "tools\qr_out\verify.js"
  if ($LASTEXITCODE -ne 0) { exit 1 }
}
exit $javaExit
