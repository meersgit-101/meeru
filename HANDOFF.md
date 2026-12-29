# Meeru — Project Handoff

## What this is
**Meeru** is a dark, studio-lit car head-unit launcher and dashboard for Android, localised for Pakistan, plus a static semantic landing page that presents and distributes it. Everything was built on this Windows PC from scratch: plain Java + Android framework Views for the app, static HTML/CSS/JS with pre-rendered local assets for the site.

## v2.0 update (app-only round)

**Deliverable:** `Meeru-v2.0.apk` — versionCode `3`, versionName `2.0.0`, 854,949 bytes, SHA-256 `EB341100C0A9E42B59E7B232D40F54D8F9E23966A1D214725521A5CAD30CA0AD`, same signing key/certificate as v1.0. `website/` was intentionally left untouched this round.

Changes in v2:
- **Free app:** trial notification pill on Home, onboarding trial line and the Settings "Trial & activation" section removed (activation math kept unused).
- **Location:** city selector expanded in Settings → Location & region; drives Home weather, map, sunset and the clock screen.
- **Android Auto (Open Headunit):** USB-first. New Settings → Android Auto mode chips: `USB cable` (default: `ACTION_CONNECT` without extras + `ACTION_CHECK_USB`), `USB + wireless`, `Wireless (Bluetooth wake)`.
- **Home styles:** `Classic` (default) and `Showroom Stage` (left rail with clock/Navigation/Music/Phone/Apps/brightness/voice/power, centre car + title, map + music cards, bottom pill widgets) selectable in Settings → Home screen & widgets. Portrait/ultrawide reflow.
- **Widgets:** pick up to 5 (9 available), removable/replaceable from Settings or by long-pressing a widget on Home. OBD-only widgets (RPM, coolant, battery, fuel) are hidden while no OBD-II adapter is connected — no empty `—` tiles.
- **Welcome ritual:** dark emblem lights up → stretches into a horizontal line of light → owner's car fades in with glowing/blinking headlights → greeting line (`Welcome to Honda Airlines, Saad`) + eyebrow (`GOOD EVENING · ALL SYSTEMS READY`) → fades into Home. Owner name, airline name and greeting template (`{airline}`, `{name}`, `{car}`) editable in Settings → Greeting & Goodbye; spoken greeting includes the custom name.
- **Goodbye ritual:** full-bleed dark car, `Goodbye, <Name>`, `TODAY'S DRIVE · X MIN · Y KM`, custom-name TTS, countdown/shutdown as before.
- **Power button:** long-press opens a minimal clock + selected city temperature screen; tap still opens the power menu.
- **Car library:** Settings → Car library / Home car opens the ref-3 picker (`CAR LIBRARY` header, preview, colour swatches, 2-column model grid, `USE THIS CAR` / `CANCEL`) with rims, plate, custom photo, Gemini and transfer still reachable.
- **Custom photo crop:** picked (Gallery/USB) and phone-transferred photos open a cropper locked to the studio frame aspect (820:366 → 1600×714) with drag/pinch and −/Fit/+ controls before saving.
- **Sport Mode:** ref-4 redesign with `SPORT` header, `SPEED | TIMER` toggle, `SPEED FROM YOUR CAR` source caption, twin arc gauges (0–240 km/h, 0–8 ×1000 RPM), 0–60/0–80/0–100 selector, big seconds timer, New best / Best stays, three stats, `GO AGAIN` / `RESULT`, track-only disclaimer. Speeds remain OBD/GPS only (never simulated); null renders `—`.
- **Visualizer source:** explicit `SYSTEM AUDIO | MIC` selector in the Visualizer and in Settings → Visualizer; mic permission is requested only when Mic is chosen; nothing is recorded.
- **Settings:** categorised main list with sub-screens (Appearance, Home screen & widgets, Greeting & Goodbye, Android Auto, Diagnostics & OBD-II, Location & region, Visualizer, About); Back returns to the main list.
- **Responsive text:** pure-Java `Ui.fitText` / `fitWidth` / `setFitWidth` shrink-to-fit helpers applied across Home, rituals, Sport, Garage and headers.
- **Tests:** `tools/LogicTests.java` extended with `WidgetCatalog`, `RitualText` and `CropMath` suites — **467 JVM checks pass**, jsQR 5/5.

## Deliverables

| Artifact | Path | Notes |
| --- | --- | --- |
| Signed release APK | `Meeru-v1.0.apk` | 820,970 bytes · SHA-256 `C82222E4B628356CA3D5C90C6F2F9D8EA340913533C4A837AA76A3B42EAFF77D` |
| Website copy of APK | `website/downloads/Meeru-v1.0.apk` | byte-identical copy, same SHA-256 |
| Landing page | `website/index.html` | self-contained; `website/` is 90 files, ~8.0 MB |
| Styles / behaviour | `website/assets/styles.css`, `website/assets/site.js`, `website/site.webmanifest` | styles built from `build/css/*.css` via `tools/build-css.ps1` |
| Media | `website/assets/img/`, `website/assets/video/` | WebP + JPEG, 13 car SVGs, icons, OG image, 20 s WebM + MP4 + poster + 10-cue VTT |
| Build & test guide | `BUILDING.md` | commands, signing, tests, asset pipeline, hosting |
| Review screenshots | `build/site/*.png` | desktop, per-theme, tablet and mobile captures from the final verification run |

### APK identity
- Package `com.carlauncher.home` · label **Meeru** · versionName `1.0.0` · versionCode `2`
- `minSdk 23` (Android 6.0+) · `targetSdk 28` · `compileSdk 34`
- Entry: `com.carlauncher.home/.MainActivity` with `MAIN`, `LAUNCHER`, `HOME`, `DEFAULT`; boot and goodbye receivers declared
- Signed with `keystore/carlauncher-release.jks` (alias `carlauncher`), v1 + v2 schemes verified; certificate SHA-256 `9152F9D197A97DF28AEFC00D6694E4853AF399558A89760E72CBF9B0C50CD595`
- No AndroidX, no third-party libraries; `lint { checkReleaseBuilds false; abortOnError false }`

## App feature summary (as built)
- **Home dashboard:** greeting + live clock/date, studio car stage, six live tiles (RPM, coolant, battery, fuel, speed, weather), offline-cached OpenStreetMap card, Android Auto card, dock. Unsupported or missing OBD-II data shows an honest `—`; long-press swaps tiles. Scales by `Ui.init()` for 1280×720, two-column landscape, three-column ultrawide (≥2.15 aspect; 1024×600, 1920×720) and portrait scroll stack.
- **Rituals:** welcome (ignition badge, line of light, car reveal, chime / TTS / custom clip ≤20 s trimmed to the last 20 s, loudness-normalised and mixed over music, tap to continue) and goodbye (drive time + GPS distance, blinking headlights, soft or spoken send-off, configurable 0–30 s countdown, default 5 s, previewable).
- **Studio Garage:** 31 vehicles (Mehran → Land Cruiser 300), 12 paints with reflection-preserving repaints, 3 rims (Sport Alloy, Mesh Spoke, Black Steel), custom registration with Punjab/Islamabad/Sindh/KPK plates, custom photo → studio conversion with optional Gemini restyle using the user's own key, phone transfer via QR + 6-digit pairing code over Wi-Fi, or USB import.
- **Live OBD-II / Diagnostics:** ELM327 over Bluetooth or Wi-Fi, standard PIDs, CAN-aware DTC parsing (headers or CAN bus, legacy ISO/KWP without count byte), 32 plain-language explanations with severity and advice, charging/heat watch, clear codes only while parked at 0 km/h — read and clear only, never ECU tuning.
- **Music visualizer:** FFT-driven 3D wave ridges, system audio by default or optional mic, theme-coloured, records nothing.
- **Sport Mode:** timed 0–60 / 0–80 / 0–100 km/h runs from GPS + OBD-II speed, per-target best times stored locally, shareable 1080×1080 result card with clear "closed course" labelling; framed for closed courses and track days only.
- **Themes:** Racing Red, Ice Blue, Amber, Violet, Ember, Green, Classic — each with night and light/day surfaces, accent/glow changes across UI, map route and car lighting; headlight illumination sync with an offline sunrise/sunset fallback per city.
- **Android Auto card:** configurable bridge — OpenHeadunit Revived (`com.andrerinas.headunitrevived`) or DiAuto (`com.diuto.autobox`), or off; automation receiver `com.andrerinas.openheadunit.automation.AutomationReceiver`, action prefix `com.andrerinas.openheadunit.`; pre-filled Bluetooth name `meer's Alto`, MAC `01:1D:B2:52:39:34`; honest state queries and uncertified third-party bridge disclaimer.
- **Onboarding & licensing:** 8-step onboarding; 14-day trial; offline activation codes `MEERU-XXXX-YYYY` (checksum `((sum(c*(i+3)))*37 + 0x5A3C) & 0xFFFF`), implemented identically in Java and `tools/meeru-activation.js`.
- **Offline-first:** all personal data on-device; only weather (Open-Meteo), cached map tiles (OpenStreetMap) and optional Gemini restyle use the network. Attributions are shown in-app and on the site.

## Landing page (website/)
- **Design:** dark studio aesthetic across seven switchable accents (`html[data-theme]`), system fonts only, no external requests. Header with theme swatches, Download CTA and mobile menu; hero with a live HTML/CSS recreation of the 1280×720 home screen (real clock/date/greeting, JS-scaled to any width, car artwork swapped per theme); stats; 9 feature cards; welcome & goodbye rituals with screenshots and step lists; Studio Garage with lineup image, six capability cards and the full 31-vehicle showroom; diagnostics, visualizer and Sport Mode splits with safety callouts; 7-card theme picker with per-theme `<picture>` screenshots; 8-step onboarding + headlight/offline/scale cards; Android Auto bridge panel with flow and uncertified disclaimer; `#tour` video with WebM/MP4, poster, captions and transcript; 6-image gallery; download section with APK facts, install steps, trial timeline and SHA-256 copy button; 10-question single-open FAQ; footer with attributions, disclaimers and year.
- **Semantics / SEO / a11y:** `lang`, viewport, skip link, landmarks, heading hierarchy, alt text on every image, `<picture>` WebP + JPEG fallbacks, `aria-pressed` on theme controls, live region for theme announcements, `aria-expanded` mobile menu, visible focus styles, reduced-motion handling, Open Graph/Twitter meta, JSON-LD `SoftwareApplication`, manifest + icons. Content is fully visible without JavaScript; JS only enhances.
- **Video:** 20.00 s, 1280×720, 30 fps, 10 slides (intro, home, welcome, garage, lineup, diagnostics, visualizer, sport, goodbye, outro), no audio, captions/transcript cover every claim. `showcase.webm` VP9 (~2.14 MB), `showcase.mp4` H.264 (~1.97 MB), poster JPG/WebP, `showcase.en.vtt` with 10 cues.
- **Honest framing:** every feature is described as in the app; the site never shows a real activation code (only `MEERU-XXXX-YYYY`), labels screens as recreations, and discloses that Android Auto uses uncertified third-party bridges, diagnostics never tune, the visualizer records nothing and Sport Mode is for closed courses only.

## Verification performed

| Check | Result |
| --- | --- |
| `assembleRelease` + `apksigner verify` | Passed; v1 + v2; cert fingerprint above |
| `aapt2 dump badging` | Package/version/SDK/label/launchable/categories as listed above |
| `tools/run-tests.ps1` (JVM logic tests + jsQR) | **338 passed, 0 failed**; jsQR 5 decoded, 0 failed |
| `node tools/meeru-activation.js --self-test` | OK, 5021 checks |
| `node tools/verify-site.mjs` (headless Edge) | **64/64 passed**: zero console/page errors, zero external requests, all images load, 7 theme switches + persistence, FAQ single-open, mobile nav (open/link/Escape), video 20.00 s 1280×720 plays with 10 caption cues, hash copy feedback, APK link + size, dashboard scale + no overflow at 1920, 1440, 1280, 1024, 768, 390, 360 px |
| Visual review | `build/site/*.png` reviewed: hero, all sections, Amber/Violet/Classic themes, tablet 820×1180, mobile 390×844 hero/nav/themes/download |

## Environment notes
- JDK 17 and Android SDK live under `C:\Users\Shahmeer\AppData\Local\opencode-tools\jdk-17` and `C:\Users\Shahmeer\AppData\Local\Android\Sdk`; Node at `C:\Program Files\nodejs\node.exe`; Edge at `C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe`.
- Node packages (`sharp`, `jsqr`, `ffmpeg-static`, `puppeteer-core`) are installed in `tools/node_modules`; there is no system ffmpeg/ImageMagick/Python dependency.
- Build, test and asset commands are documented in `BUILDING.md`.
- **Keep `keystore/carlauncher-release.jks` and `keystore.properties` safe** — future APKs must use the same key to upgrade over v1.0.

## Not done / next steps
1. **On-hardware run is still required.** This environment had no emulator/AVD, system images or USB-connected head unit (`adb devices` empty), so the APK is statically verified and logic-tested but has not been launched on the physical 1280×720 Android 8.1 head unit. First installs should check: HOME chooser, boot receiver, welcome/goodbye animation timing, real OBD-II adapter pairing, Android Auto bridge state flows, and touch-target feel at 1280×720.
2. Publish `website/` to a real domain; then replace relative `og:image` / `twitter:image` values with absolute URLs and optionally add a sitemap/robots file.
3. `lintRelease` is not gating releases; if a clean lint report is wanted, run it with the environment from `BUILDING.md`. No `NewApi` violations were reported when last run.
4. Android Auto wireless projection remains dependent on the user's phone, OpenHeadunit Revived/DiAuto version and head-unit Bluetooth stack; the card reports real state and does not pretend to succeed.
