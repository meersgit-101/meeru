# Building, Testing & Signing Meeru

Everything here runs on this Windows PC with the toolchain already installed. The app is plain Java + Android framework Views (no AndroidX, no third-party libraries); the landing page is static HTML/CSS/JS with pre-built local assets.

## v3.0 notes

- Version bumped in `app/build.gradle`: `versionCode 4`, `versionName "3.0.0"`. Signed release output: `Meeru-v3.0.apk` (copy of `app/build/outputs/apk/release/app-release.apk`), 923,186 bytes, SHA-256 `BD857405C7530F2132EE777B91E16D9BFC292830A18FB599498CF4E6F66B2926`.
- New pure-Java helpers covered by `tools/run-tests.ps1` (625 checks): `core/BrandLogos.java`, `core/LightSpots.java`, `core/TripMath.java`, `core/VisualizerMath.java`.
- New services: `services/AudioCaptureService.java` (`mediaProjection` foreground service), `services/MapsNavService.java` + `services/MapsNavStore.java` (notification-listener bridge for live Google Maps navigation), `services/Updater.java` + `services/UpdateInstallReceiver.java` (in-app update check/download/install). New overlay: `screens/LightSpotOverlay.java`. New drawables: `res/drawable/brand_*.xml` (27 manufacturer marks).
- Manifest additions: `POST_NOTIFICATIONS`, `REQUEST_INSTALL_PACKAGES`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`; services `MapsNavService` (notification listener) and `AudioCaptureService` (mediaProjection), receiver `UpdateInstallReceiver`.
- **In-app updates:** `version.json` at the repo root is the update manifest read from `https://raw.githubusercontent.com/meersgit-101/meeru/main/version.json`; it points at `Meeru-v3.0.apk` and its `sha256`. For a new release, bump `versionCode`/`versionName` in `app/build.gradle`, rebuild, replace the APK at the repo root, then update `version.json` (`versionCode`, `versionName`, `apk`, `sha256`, `notes`) and push both. Never mention the repository URL in app UI.
- New runtime permissions to test on device: notification access (Settings -> Notification access -> Meeru) for the live navigation card; MediaProjection consent dialog for system-audio capture; "Install unknown apps" for in-app updates.
- App-only release: `website/` was not rebuilt or modified in this round.
- Rebuild: same command as below (`gradlew.bat assembleRelease`), then run `tools\run-tests.ps1`, copy `app\build\outputs\apk\release\app-release.apk` to `Meeru-v3.0.apk`, update the hash in `version.json`, and verify with `apksigner verify --print-certs` / `aapt2 dump badging`.

## v2.0 notes

- Version bumped in `app/build.gradle`: `versionCode 3`, `versionName "2.0.0"`. Signed release output: `Meeru-v2.0.apk` (copy of `app/build/outputs/apk/release/app-release.apk`), SHA-256 `EB341100C0A9E42B59E7B232D40F54D8F9E23966A1D214725521A5CAD30CA0AD`.
- New pure-Java helpers covered by `tools/run-tests.ps1` (467 checks): `core/WidgetCatalog.java`, `core/RitualText.java`, `core/CropMath.java`.
- New UI units (compile-verified only, no device attached): `views/EmblemRevealView.java`, `views/ArcGaugeView.java`, `views/CropView.java`, `screens/ClockOverlay.java`, `screens/CropOverlay.java`; rewritten screens `HomeScreen`, `SettingsScreen`, `GarageScreen`, `SportScreen`, `WelcomeOverlay`, `GoodbyeOverlay`, `VisualizerScreen`.
- App-only release: `website/` was not rebuilt or modified in this round.
- Rebuild: same command as below (`gradlew.bat assembleRelease`), then run `tools\run-tests.ps1`, copy `app\build\outputs\apk\release\app-release.apk` to `Meeru-v2.0.apk`, and verify with `apksigner verify --print-certs` / `aapt2 dump badging`.

## 1. Toolchain locations

| Tool | Location |
| --- | --- |
| JDK 17 (Temurin) | `C:\Users\Shahmeer\AppData\Local\opencode-tools\jdk-17` |
| Android SDK | `C:\Users\Shahmeer\AppData\Local\Android\Sdk` (`platforms;android-34`, `build-tools;34.0.0`, `platform-tools`) |
| Gradle | Wrapper `gradlew.bat` (Gradle 8.9, cached) |
| Node.js | `C:\Program Files\nodejs\node.exe` (v22) |
| Microsoft Edge | `C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe` (used headless by the asset + verification scripts) |
| `local.properties` | `sdk.dir=C:/Users/Shahmeer/AppData/Local/Android/Sdk` |

`setup-toolchain.ps1` re-installs the JDK/SDK/Gradle if they are ever lost; it is not needed for normal builds.

## 2. App configuration

- **Package / applicationId:** `com.carlauncher.home` · **label:** Meeru
- **Version:** `versionName "1.0.0"` · `versionCode 2`
- **SDK levels:** `minSdk 23` (Android 6.0+) · `targetSdk 28` · `compileSdk 34`
- **Stack:** plain Java, programmatic UI, custom Canvas views, `android.useAndroidX=false`. No external dependencies, so the APK is small (~0.8 MB) and light on weak head-unit CPUs.
- **Launcher role:** `MainActivity` is the HOME entry (`MAIN` + `LAUNCHER` + `HOME` + `DEFAULT`); boot and goodbye receivers are declared in `AndroidManifest.xml`.
- **Lint:** `lint { checkReleaseBuilds false; abortOnError false }` in `app/build.gradle`.

Source layout (`app/src/main/java/com/carlauncher/home/`): `core/` (Theme, VehicleLibrary, Prefs, audio, rendering…), `obd/` (ELM327 transport, PID polling, DTC parsing), `services/` (Activation, automation bridge, audio, update helpers), `ui/` (Home, Garage, Diagnostics, Visualizer, Sport, Settings, Onboarding, Rituals) and `widgets/` (custom views).

## 3. Signing

- **Keystore:** `keystore/carlauncher-release.jks` — keep it safe and reuse it for every future release, or updates will not install over the previous version.
- **Properties:** `keystore.properties` (`storeFile`, `storePassword`, `keyAlias=carlauncher`, `keyPassword`). It is read by `app/build.gradle`; the release build is signed automatically.
- **Schemes:** APK Signature Scheme **v2** is enabled (`enableV2Signing = true`), and AGP also emits a **v1** JAR signature because `minSdk 23`; `apksigner verify` reports both.
- **Current release certificate SHA-256:**
  `9152F9D197A97DF28AEFC00D6694E4853AF399558A89760E72CBF9B0C50CD595`

## 4. Build the release APK (PowerShell)

```powershell
$env:JAVA_HOME = "C:\Users\Shahmeer\AppData\Local\opencode-tools\jdk-17"
$env:ANDROID_HOME = "C:\Users\Shahmeer\AppData\Local\Android\Sdk"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
.\gradlew.bat assembleRelease --console=plain
Copy-Item app\build\outputs\apk\release\app-release.apk .\Meeru-v1.0.apk -Force
Copy-Item .\Meeru-v1.0.apk .\website\downloads\Meeru-v1.0.apk -Force
```

## 5. Verify the APK

```powershell
$bt = "$env:ANDROID_HOME\build-tools\34.0.0"
& "$bt\apksigner.bat" verify --verbose --print-certs .\Meeru-v1.0.apk
& "$bt\aapt2.exe" dump badging .\Meeru-v1.0.apk | Select-String "package:|sdkVersion|targetSdk|application-label:|launchable-activity|category"
Get-FileHash .\Meeru-v1.0.apk -Algorithm SHA256
```

Expected for this build:

- File size **820,970 bytes**; SHA-256 **`C82222E4B628356CA3D5C90C6F2F9D8EA340913533C4A837AA76A3B42EAFF77D`**
- `Verifies` v1 and v2; package `com.carlauncher.home` versionCode `2` versionName `1.0.0`; `sdkVersion:'23'`; `targetSdkVersion:'28'`; label `Meeru`; launchable activity `com.carlauncher.home/.MainActivity` with categories `LAUNCHER`, `HOME`, `DEFAULT`.

## 6. Tests

### JVM logic tests (no device needed)
```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\run-tests.ps1
```
Compiles `tools/LogicTests.java` against the pure-Java app sources and runs **338 checks** (expected `RESULT: 338 passed, 0 failed`), covering activation math, theme/vehicle catalogues, DTC parsing (CAN-aware vs legacy), trip math, weather parsing, unit formatting, QR encoder matrices, and more. The script then feeds the generated QR matrices to `jsQR` (5 decoded, 0 failed).

### Activation code generator
```powershell
node tools\meeru-activation.js --self-test        # expects: self-test OK (5021 checks)
node tools\meeru-activation.js --generate          # prints a valid MEERU-XXXX-YYYY code
```
`tools/meeru-activation.js` mirrors `services/Activation.java` exactly (checksum `((sum(c*(i+3)))*37 + 0x5A3C) & 0xFFFF`). Do not publish real codes on the website — it only shows the `MEERU-XXXX-YYYY` format.

## 7. Website (static landing page)

The landing page lives entirely in `website/` and is self-contained: no external fonts, scripts, images or requests.

```
website/
  index.html                  semantic markup, inline SVG icon sprite, JSON-LD, OG/Twitter meta
  site.webmanifest
  assets/styles.css           built from build/css/*.css (do not edit by hand)
  assets/site.js              deferred: themes, live clock, dashboard scaling, mobile nav, FAQ, reveal, copy hash
  assets/img/                 WebP + JPEG screenshots, per-theme home shots, icons, OG image, cars/*.svg
  assets/video/               showcase.webm, showcase.mp4, posters, showcase.en.vtt (10 cues, 20.00 s)
  downloads/Meeru-v1.0.apk    copy of the signed release APK
```

### Rebuilding website assets
All Node dependencies are already installed under `tools/node_modules` (`sharp`, `jsqr`, `ffmpeg-static`, `puppeteer-core`).

```powershell
# 1. CSS partials -> website/assets/styles.css
powershell -NoProfile -ExecutionPolicy Bypass -File tools\build-css.ps1

# 2. Screenshots, responsive WebP/JPEG, per-theme shots, icons, car SVGs, 20 s showcase video + captions
node tools\build-assets.mjs all      # or: images | themes | video   (all ≈ 110 s)

# 3. Verify the landing page in headless Edge (64 checks) and optionally capture review screenshots
node tools\verify-site.mjs           # add --shots to refresh build/site/*.png
```

- **CSS partials:** `build/css/01-base.css` (tokens, themes, header, buttons), `02-hero-dash.css` (hero + live 1280×720 dashboard recreation), `03-sections.css`, `04-split-themes.css`, `05-download-faq-footer.css` (download, FAQ, footer, reveal, responsive, reduced motion). Edit the partials, then run `tools\build-css.ps1`.
- **Mockups & screenshots:** `tools/mockups/*.html` are 1280×720 recreations of the app screens, rendered through `tools/shot.mjs` using Edge + puppeteer-core. `tools/mockups/car.js` draws the studio cars; `mock.js` expands icons and mounts cars. Add `?theme=blue` etc. to preview an accent theme.
- **Car SVGs:** `website/assets/img/cars/civic-<theme>.svg` for the seven hero themes plus `alto-silver`, `fortuner-black`, `sportage-orange`, `civic-white`, `corolla-blue`, `swift-green` for the gallery/lineup.
- **Video:** 20.00 s, 1280×720, 30 fps, 10 cross-faded slides, no audio, burned-in text; delivered as VP9 WebM (~2.0 MB) and H.264 MP4 (~1.9 MB) with poster and an English WebVTT caption track. Every claim on screen has a matching caption/transcript cue.
- **`tools\verify-site.mjs`** checks: console/page errors, zero external requests, all images loaded, all 7 themes (attribute, hero car swap, pressed states, theme-color, persistence), dashboard scaling at 1920/1440/1024/768/390/360, overflow at every width, mobile nav open/close/Escape, single-open FAQ, video duration/playback/captions, copy-hash button, APK link + size. Latest result: **64/64 passed**.

### Hosting
Serve the `website/` folder from any static host (or open `index.html` directly from disk — it works over `file://` too). For social previews, update the `og:image` / `twitter:image` meta tags to absolute URLs once a domain is known.

## 8. Install on the head unit (sideload)

1. Copy `Meeru-v1.0.apk` to the head unit (direct download, USB drive, or send from a phone) and open it with a file manager; allow "install unknown apps"/"unknown sources" when Android asks.
2. Open Meeru and finish the 8-step onboarding (theme, car, paint/rims/plate, rituals, optional OBD-II, optional Android Auto bridge, permissions).
3. Press **HOME**, choose **Meeru**, then **Always**. The stock launcher stays installed; switch back any time under Settings → Apps → Default apps → Home app.
4. Optional: pair an ELM327 adapter (Bluetooth or Wi-Fi) in Diagnostics; install OpenHeadunit Revived or DiAuto separately if you want the Android Auto card to work.

## 9. Known caveats

- **No on-device runtime verification was possible in this environment** (no emulator/AVD, no system images, no USB-connected head unit). The APK is compiled, signed and verified statically, and all pure-Java logic is covered by the JVM tests; UI behaviour on the physical 1280×720 Android 8.1 head unit still needs a real install check.
- Android Auto projection depends on third-party uncertified bridges (OpenHeadunit Revived / DiAuto), the phone and the head unit's Bluetooth stack; Meeru only sends the documented automation intents and reports state.
- OBD-II features are read-only plus parked-only code clearing; they never write calibrations or tune the ECU. Always show ELM327-compatible adapters only.
- Sport Mode is labelled for closed courses/track days only. The visualizer never records audio. Weather (Open-Meteo), map tiles (OpenStreetMap, cached) and optional Gemini photo restyling (user-supplied key) are the only network users.
