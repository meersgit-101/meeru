# Finishes installing portable JDK 17, Android SDK, and Gradle for building the CarLauncher APK.
# Safe to re-run, safe against partial downloads, and safe against concurrent runs (mutex).
# No admin rights needed.
$ErrorActionPreference = "Stop"

# Single-instance lock across sessions
$mutex = New-Object System.Threading.Mutex($false, "Global\CarLauncherToolchainSetup")
if (-not $mutex.WaitOne(0)) {
    Write-Host "Another toolchain setup is already running. Waiting for it to finish..."
    $mutex.WaitOne() | Out-Null
    Write-Host "Other setup finished; verifying toolchain..."
}

try {
    $tools = "C:\Users\Shahmeer\AppData\Local\opencode-tools"
    $sdk   = "C:\Users\Shahmeer\AppData\Local\Android\Sdk"
    $dl    = "C:\Users\Shahmeer\AppData\Local\Temp\opencode\android-dl"

    New-Item -ItemType Directory -Force -Path $tools, "$sdk\cmdline-tools", $dl | Out-Null

    Add-Type -AssemblyName System.IO.Compression.FileSystem

    function Test-ZipValid($path) {
        if (-not (Test-Path $path)) { return $false }
        try {
            $zip = [System.IO.Compression.ZipFile]::OpenRead($path)
            try {
                if ($zip.Entries.Count -lt 10) { return $false }
                # Try reading the last entry to ensure central directory & tail are present
                $last = $zip.Entries[$zip.Entries.Count - 1]
                $s = $last.Open()
                $buf = New-Object byte[] 4096
                while ($s.Read($buf, 0, $buf.Length) -gt 0) {}
                $s.Close()
                return $true
            } finally {
                $zip.Dispose()
            }
        } catch {
            return $false
        }
    }

    function Wait-IfCurlDownloading($path, $timeoutSeconds = 900) {
        $sw = [Diagnostics.Stopwatch]::StartNew()
        while ($sw.Elapsed.TotalSeconds -lt $timeoutSeconds) {
            $active = Get-CimInstance Win32_Process -Filter "Name = 'curl.exe'" -ErrorAction SilentlyContinue |
                Where-Object { $_.CommandLine -and $_.CommandLine.Contains((Split-Path $path -Leaf)) }
            if (-not $active) { return }
            Write-Host "Waiting for in-progress download of $(Split-Path $path -Leaf) ($([math]::Round((Get-Item $path).Length/1MB,1)) MB so far)..."
            Start-Sleep -Seconds 10
        }
        throw "Timed out waiting for background curl download of $path"
    }

    function Get-ValidZip($url, $outFile) {
        Wait-IfCurlDownloading $outFile
        if (Test-ZipValid $outFile) {
            Write-Host "Using existing valid zip: $outFile"
            return
        }
        if (Test-Path $outFile) {
            Write-Host "Existing zip is partial/corrupt; removing: $outFile"
            Remove-Item $outFile -Force
        }
        $tmp = "$outFile.partial"
        if (Test-Path $tmp) { Remove-Item $tmp -Force }
        Write-Host "Downloading $url -> $outFile"
        & curl.exe -L --fail --retry 5 --retry-delay 3 -C - -o $tmp $url
        if ($LASTEXITCODE -ne 0) { throw "Download failed: $url" }
        if (-not (Test-ZipValid $tmp)) { throw "Downloaded zip failed integrity check: $tmp" }
        Move-Item $tmp $outFile -Force
    }

    # 1. JDK 17
    $jdkZip = "$dl\jdk17.zip"
    $jdkDir = "$tools\jdk-17"
    if (-not (Test-Path "$jdkDir\bin\java.exe")) {
        Get-ValidZip "https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse" $jdkZip
        Write-Host "Extracting JDK 17..."
        $extract = "$tools\jdk-extract"
        if (Test-Path $extract) { Remove-Item $extract -Recurse -Force }
        Expand-Archive -Path $jdkZip -DestinationPath $extract -Force
        $inner = Get-ChildItem $extract -Directory | Select-Object -First 1
        if (-not $inner) { throw "JDK zip had no top-level folder" }
        Move-Item $inner.FullName $jdkDir -Force
        Remove-Item $extract -Recurse -Force -ErrorAction SilentlyContinue
    }
    $env:JAVA_HOME = $jdkDir
    $env:Path = "$jdkDir\bin;$env:Path"
    & "$jdkDir\bin\java.exe" -version
    if ($LASTEXITCODE -ne 0) { throw "java.exe failed to run" }

    # 2. Android SDK command-line tools
    $cmdZip = "$dl\cmdline-tools.zip"
    $cmdLatest = "$sdk\cmdline-tools\latest"
    if (-not (Test-Path "$cmdLatest\bin\sdkmanager.bat")) {
        Get-ValidZip "https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip" $cmdZip
        Write-Host "Extracting Android command-line tools..."
        $extract = "$sdk\cmdline-tools\_extract"
        if (Test-Path $extract) { Remove-Item $extract -Recurse -Force }
        Expand-Archive -Path $cmdZip -DestinationPath $extract -Force
        Move-Item "$extract\cmdline-tools" $cmdLatest -Force
        Remove-Item $extract -Recurse -Force -ErrorAction SilentlyContinue
    }

    # 3. Accept licenses and install platform/build-tools
    $env:ANDROID_HOME = $sdk
    $env:ANDROID_SDK_ROOT = $sdk
    $sdkmanager = "$cmdLatest\bin\sdkmanager.bat"

    Write-Host "Accepting SDK licenses..."
    1..30 | ForEach-Object { "y" } | & $sdkmanager --sdk_root="$sdk" --licenses

    Write-Host "Installing platform android-34, build-tools 34.0.0, platform-tools..."
    & $sdkmanager --sdk_root="$sdk" "platform-tools" "platforms;android-34" "build-tools;34.0.0"
    if ($LASTEXITCODE -ne 0) { throw "sdkmanager install failed" }

    # 4. Gradle (for wrapper generation)
    $gradleZip = "$dl\gradle.zip"
    $gradleDir = "$tools\gradle-8.9"
    if (-not (Test-Path "$gradleDir\bin\gradle.bat")) {
        Get-ValidZip "https://services.gradle.org/distributions/gradle-8.9-bin.zip" $gradleZip
        Write-Host "Extracting Gradle..."
        Expand-Archive -Path $gradleZip -DestinationPath $tools -Force
    }

    # Write local.properties in this project folder
    $projDir = Split-Path -Parent $MyInvocation.MyCommand.Path
    $sdkPropPath = ($sdk -replace '\\', '/')
    Set-Content -Path (Join-Path $projDir "local.properties") -Value "sdk.dir=$sdkPropPath" -Encoding ASCII

    Write-Host ""
    Write-Host "TOOLCHAIN READY:"
    Write-Host "  JAVA_HOME=$jdkDir"
    Write-Host "  ANDROID_HOME=$sdk"
    Write-Host "  Gradle=$gradleDir\bin\gradle.bat"
    Write-Host "  ADB=C:\Users\Shahmeer\Downloads\platform-tools-latest-windows\platform-tools\adb.exe"
} finally {
    $mutex.ReleaseMutex() | Out-Null
    $mutex.Dispose()
}
