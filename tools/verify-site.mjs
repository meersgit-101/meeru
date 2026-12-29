// Verifies the static Meeru landing page in headless Edge: themes, FAQ, nav, dashboard scaling,
// video, copy button, overflow at several widths, console errors and that no external request is made.
// Usage: node tools/verify-site.mjs [--shots]
import puppeteer from "puppeteer-core";
import fs from "node:fs";
import path from "node:path";
import { pathToFileURL } from "node:url";

const EDGE = "C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe";
const ROOT = process.cwd();
const SITE = path.join(ROOT, "website", "index.html");
const URL = pathToFileURL(SITE).href;
const SHOTS = path.join(ROOT, "build", "site");
const wantShots = process.argv.includes("--shots");
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

const results = [];
let failures = 0;
function check(name, cond, detail) {
  results.push({ name, ok: !!cond, detail: detail === undefined ? "" : String(detail) });
  if (!cond) failures++;
  console.log(`${cond ? "PASS" : "FAIL"}  ${name}${detail !== undefined ? "  — " + detail : ""}`);
}

const browser = await puppeteer.launch({
  executablePath: EDGE,
  headless: "new",
  args: ["--no-first-run", "--no-default-browser-check", "--hide-scrollbars", "--allow-file-access-from-files", "--autoplay-policy=no-user-gesture-required"],
  defaultViewport: { width: 1440, height: 900, deviceScaleFactor: 1 },
  protocolTimeout: 180000,
});
const page = await browser.newPage();
const consoleErrors = [];
const pageErrors = [];
const requests = [];
const failedRequests = [];
page.on("console", (m) => { if (m.type() === "error") consoleErrors.push(m.text()); });
page.on("pageerror", (e) => pageErrors.push(String(e)));
page.on("request", (r) => requests.push(r.url()));
page.on("requestfailed", (r) => {
  const err = r.failure() && r.failure().errorText;
  // Chromium reports ERR_ABORTED for media range requests when a video is paused, seeked or reloaded; not a real failure.
  if (err === "net::ERR_ABORTED" && /\.(webm|mp4)(\?|$)/.test(r.url())) return;
  failedRequests.push(`${r.url()} (${err})`);
});

await page.goto(URL, { waitUntil: "load", timeout: 60000 });
await page.evaluate(() => { document.documentElement.style.scrollBehavior = "auto"; });
await sleep(600);

/* ---------- initial state ---------- */
const title = await page.title();
check("page title", /Meeru/.test(title), title);
const initial = await page.evaluate(() => ({
  theme: document.documentElement.getAttribute("data-theme"),
  heroCar: document.querySelector("[data-hero-car]").getAttribute("src"),
  themeColor: document.querySelector('meta[name="theme-color"]').content,
  pressed: [...document.querySelectorAll('[data-set-theme][aria-pressed="true"]')].map((b) => b.dataset.setTheme + ":" + (b.className || b.tagName)),
  sections: [...document.querySelectorAll("main section[id]")].map((s) => s.id),
  h1: document.querySelector("h1").textContent.replace(/\s+/g, " ").trim(),
  revealHidden: [...document.querySelectorAll(".reveal")].filter((e) => !e.classList.contains("is-visible")).length,
  imageCount: document.images.length,
}));
check("default theme is red", initial.theme === "red", initial.theme);
check("default hero car is civic-red.svg", initial.heroCar === "assets/img/cars/civic-red.svg", initial.heroCar);
check("three button groups pressed for red (swatch, pill, card)", initial.pressed.length === 3, initial.pressed.join(", "));
check("meta theme-color red", initial.themeColor === "#FF3B4E", initial.themeColor);
check("all expected sections exist", ["top", "features", "rituals", "garage", "diagnostics", "visualizer", "sport", "themes", "experience", "android-auto", "tour", "gallery", "download", "faq"].every((id) => initial.sections.includes(id)), initial.sections.join(","));

/* ---------- dashboard scale at 1440 ---------- */
const dashInfo = await page.evaluate(() => {
  const vp = document.querySelector("[data-dash-viewport]");
  const d = document.querySelector("[data-dash]");
  const r = vp.getBoundingClientRect();
  const dr = d.getBoundingClientRect();
  const m = new DOMMatrixReadOnly(getComputedStyle(d).transform);
  return { vw: r.width, vh: r.height, dw: dr.width, dh: dr.height, scale: m.a, expected: r.width / 1280, clock: document.querySelector("[data-dash-clock]").textContent, greet: document.querySelector("[data-dash-greeting]").textContent, date: document.querySelector("[data-dash-date]").textContent };
});
check("dashboard scaled to fit at 1440", Math.abs(dashInfo.scale - dashInfo.expected) < 0.002, `scale ${dashInfo.scale.toFixed(4)} vs ${dashInfo.expected.toFixed(4)}`);
check("dashboard box matches viewport (16:9)", Math.abs(dashInfo.dw - dashInfo.vw) < 1.5 && Math.abs(dashInfo.dh - dashInfo.vh) < 1.5 && Math.abs(dashInfo.vw / dashInfo.vh - 16 / 9) < 0.01, `${dashInfo.vw.toFixed(1)}x${dashInfo.vh.toFixed(1)} → dash ${dashInfo.dw.toFixed(1)}x${dashInfo.dh.toFixed(1)}`);
check("dashboard clock is live (HH:MM)", /^\d{2}:\d{2}$/.test(dashInfo.clock), `${dashInfo.clock} · ${dashInfo.greet} · ${dashInfo.date}`);

/* ---------- scroll through to trigger lazy images + reveal ---------- */
const totalH = await page.evaluate(() => document.documentElement.scrollHeight);
for (let y = 0; y <= totalH; y += 500) {
  await page.evaluate((yy) => window.scrollTo(0, yy), y);
  await sleep(140);
}
await sleep(700);
// Make sure every lazy image and every reveal target has been scrolled into view at least once.
// (Headless Chromium can lag IntersectionObserver updates during large programmatic jumps.)
for (const handle of await page.$$(".reveal")) {
  try { await handle.scrollIntoView(); await sleep(110); } catch (e) { /* ignore */ }
}
for (const handle of await page.$$("img")) {
  try { await handle.scrollIntoView(); await sleep(80); } catch (e) { /* ignore */ }
}
await sleep(500);
await page.evaluate(() => window.scrollTo(0, 0));
await sleep(300);
const afterScroll = await page.evaluate(async () => {
  // wait for any stragglers, but never hang on an image the browser refuses to load
  const imgs = [...document.images];
  const settle = (i) => new Promise((res) => {
    if (i.complete) return res();
    const t = setTimeout(res, 4000);
    const done = () => { clearTimeout(t); res(); };
    i.addEventListener("load", done, { once: true });
    i.addEventListener("error", done, { once: true });
  });
  await Promise.all(imgs.map(settle));
  return {
    broken: imgs.filter((i) => !i.complete || i.naturalWidth === 0).map((i) => i.currentSrc || i.src),
    loaded: imgs.filter((i) => i.complete && i.naturalWidth > 0).length,
    total: imgs.length,
    hiddenReveals: [...document.querySelectorAll(".reveal")].filter((e) => !e.classList.contains("is-visible")).length,
    hiddenList: [...document.querySelectorAll(".reveal")].filter((e) => !e.classList.contains("is-visible")).map((e) => (e.closest("section,article,ul") || {}).id + "|" + String(e.className).split(" ")[0] + "@" + Math.round(e.getBoundingClientRect().top + window.scrollY) + "+h" + Math.round(e.getBoundingClientRect().height)),
    webpSupport: document.createElement("picture").constructor ? true : false,
    pictureSources: document.querySelectorAll("picture source[type='image/webp']").length,
    pictures: document.querySelectorAll("picture").length,
    videoSources: [...document.querySelectorAll("video source")].map((s) => s.getAttribute("src") + " [" + s.type + "]"),
    tracks: [...document.querySelectorAll("video track")].map((t) => t.getAttribute("src") + " [" + t.kind + "]"),
    detailsCount: document.querySelectorAll("details.faq-item").length,
    jsonLd: !!document.querySelector('script[type="application/ld+json"]'),
    scrollW: document.documentElement.scrollWidth,
    innerW: window.innerWidth,
  };
});
check("all images load", afterScroll.broken.length === 0, `${afterScroll.loaded}/${afterScroll.total} loaded${afterScroll.broken.length ? " · broken: " + afterScroll.broken.join(", ") : ""}`);
check("all reveal elements became visible after scrolling", afterScroll.hiddenReveals === 0, afterScroll.hiddenReveals + " still hidden " + afterScroll.hiddenList.join(" ; "));
check("every picture has a WebP source", afterScroll.pictures === afterScroll.pictureSources && afterScroll.pictures >= 15, `${afterScroll.pictureSources}/${afterScroll.pictures}`);
check("video has WebM + MP4 sources and captions", afterScroll.videoSources.length === 2 && afterScroll.tracks.some((t) => /captions/.test(t)), afterScroll.videoSources.join(" | ") + " · " + afterScroll.tracks.join(" | "));
check("10 FAQ accordion items present", afterScroll.detailsCount === 10, afterScroll.detailsCount);
check("JSON-LD present", afterScroll.jsonLd);
check("no horizontal overflow at 1440", afterScroll.scrollW <= afterScroll.innerW + 1, `scrollWidth ${afterScroll.scrollW} vs ${afterScroll.innerW}`);

/* ---------- theme switching ---------- */
await page.evaluate(() => window.scrollTo(0, 0));
await sleep(200);
const blue = await page.evaluate(async () => {
  document.querySelector('.theme-pill[data-set-theme="blue"]').click();
  await new Promise((r) => setTimeout(r, 350));
  const img = document.querySelector("[data-hero-car]");
  return {
    theme: document.documentElement.getAttribute("data-theme"),
    heroCar: img.getAttribute("src"),
    heroLoaded: img.complete && img.naturalWidth > 0,
    themeColor: document.querySelector('meta[name="theme-color"]').content,
    pressed: [...document.querySelectorAll('[data-set-theme][aria-pressed="true"]')].map((b) => b.dataset.setTheme),
    stored: localStorage.getItem("meeru-theme"),
    status: document.querySelector("[data-theme-status]").textContent,
    accent: getComputedStyle(document.documentElement).getPropertyValue("--accent").trim(),
    carBBox: (() => { const r = img.getBoundingClientRect(); return [Math.round(r.width), Math.round(r.height)]; })(),
  };
});
check("clicking Ice Blue pill sets data-theme=blue", blue.theme === "blue", blue.theme);
check("hero car swaps to civic-blue.svg and loads", blue.heroCar === "assets/img/cars/civic-blue.svg" && blue.heroLoaded, blue.heroCar);
check("meta theme-color follows theme", blue.themeColor === "#39B8FF", blue.themeColor);
check("three Ice Blue buttons pressed, red not", blue.pressed.length === 3 && blue.pressed.every((k) => k === "blue"), blue.pressed.join(","));
check("theme persisted to localStorage", blue.stored === "blue", blue.stored);
check("live-region announces theme", /Ice Blue/.test(blue.status), blue.status);
check("CSS accent variable updated", blue.accent.toUpperCase() === "#39B8FF", blue.accent);
check("hero car has visible size after swap", blue.carBBox[0] > 100 && blue.carBBox[1] > 50, blue.carBBox.join("x"));

const cardTheme = await page.evaluate(async () => {
  document.querySelector('.theme-card[data-set-theme="amber"]').click();
  await new Promise((r) => setTimeout(r, 450));
  const img = document.querySelector("[data-hero-car]");
  return { theme: document.documentElement.dataset.theme, heroCar: img.getAttribute("src"), loaded: img.complete && img.naturalWidth > 0, onAccent: getComputedStyle(document.documentElement).getPropertyValue("--on-accent").trim() };
});
check("clicking Amber theme card switches theme + car", cardTheme.theme === "amber" && cardTheme.heroCar === "assets/img/cars/civic-amber.svg" && cardTheme.loaded, cardTheme.heroCar);
check("amber uses dark on-accent ink", cardTheme.onAccent.toUpperCase() === "#1A1000", cardTheme.onAccent);

// every theme swaps its car successfully
const allThemes = await page.evaluate(async () => {
  const out = [];
  for (const key of ["red", "blue", "amber", "violet", "ember", "green", "classic"]) {
    document.querySelector('.swatch[data-set-theme="' + key + '"]').click();
    await new Promise((r) => setTimeout(r, 220));
    const img = document.querySelector("[data-hero-car]");
    if (!img.complete) await new Promise((res) => { img.addEventListener("load", res, { once: true }); img.addEventListener("error", res, { once: true }); });
    out.push({ key, src: img.getAttribute("src"), ok: img.complete && img.naturalWidth > 0, theme: document.documentElement.dataset.theme });
  }
  document.querySelector('.swatch[data-set-theme="red"]').click();
  await new Promise((r) => setTimeout(r, 300));
  return out;
});
check("all 7 themes swap the hero car and load", allThemes.every((t) => t.ok && t.theme === t.key && t.src === `assets/img/cars/civic-${t.key}.svg`), allThemes.map((t) => `${t.key}:${t.ok ? "ok" : "BROKEN"}`).join(" "));

// reload persistence
await page.evaluate(() => { document.querySelector('.swatch[data-set-theme="green"]').click(); });
await sleep(150);
await page.reload({ waitUntil: "load" });
await sleep(500);
const persisted = await page.evaluate(() => ({ theme: document.documentElement.dataset.theme, car: document.querySelector("[data-hero-car]").getAttribute("src") }));
check("theme choice persists across reload", persisted.theme === "green" && persisted.car === "assets/img/cars/civic-green.svg", `${persisted.theme} · ${persisted.car}`);
await page.evaluate(() => localStorage.removeItem("meeru-theme"));

/* ---------- FAQ accordions ---------- */
const faq = await page.evaluate(async () => {
  const items = [...document.querySelectorAll("details.faq-item")];
  const wait = () => new Promise((r) => setTimeout(r, 120));
  items[0].querySelector("summary").click(); await wait();
  const firstOpen = items[0].open;
  items[2].querySelector("summary").click(); await wait();
  const secondState = { first: items[0].open, third: items[2].open };
  items[2].querySelector("summary").click(); await wait();
  const closed = items[2].open;
  return { firstOpen, secondState, closed };
});
check("FAQ first item opens", faq.firstOpen);
check("FAQ opening a third item closes the first (single-open)", faq.secondState.first === false && faq.secondState.third === true, JSON.stringify(faq.secondState));
check("FAQ item closes when clicked again", faq.closed === false);

/* ---------- video ---------- */
const video = await page.evaluate(async () => {
  const v = document.querySelector("[data-showcase]");
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));
  if (v.readyState < 1) { try { v.load(); } catch (e) {} await wait(600); }
  await wait(500);
  const before = {
    duration: v.duration, w: v.videoWidth, h: v.videoHeight, readyState: v.readyState, networkState: v.networkState,
    currentSrc: v.currentSrc.split("/").slice(-1)[0], poster: v.getAttribute("poster"),
    tracks: v.textTracks ? v.textTracks.length : 0,
    controls: v.controls, preload: v.preload,
  };
  let played = false, t = 0, err = null;
  try { await v.play(); await wait(900); t = v.currentTime; played = t > 0.05; v.pause(); } catch (e) { err = String(e); }
  let cueCount = 0, mode = "none";
  if (v.textTracks && v.textTracks.length) { v.textTracks[0].mode = "showing"; mode = v.textTracks[0].mode; cueCount = v.textTracks[0].cues ? v.textTracks[0].cues.length : -1; await wait(200); cueCount = v.textTracks[0].cues ? v.textTracks[0].cues.length : cueCount; }
  return { before, played, t, err, cueCount, mode, readyStateAfter: v.readyState, durationAfter: v.duration };
});
check("video metadata loads", video.before.duration > 19.5 && video.before.duration < 20.5, `duration ${Number(video.before.duration).toFixed(2)}s · ${video.before.w}x${video.before.h} · src ${video.before.currentSrc} · readyState ${video.before.readyState}`);
check("video is 1280x720", video.before.w === 1280 && video.before.h === 720, `${video.before.w}x${video.before.h}`);
check("video plays (time advances)", video.played, `t=${video.t.toFixed(2)}s ${video.err || ""}`);
check("captions track present, showing, 10 cues", video.before.tracks >= 1 && video.cueCount === 10, `tracks ${video.before.tracks} · mode ${video.mode} · cues ${video.cueCount}`);
check("video has controls + poster", video.before.controls && /showcase-poster\.jpg$/.test(video.before.poster), video.before.poster);
await page.evaluate(() => { const v = document.querySelector("[data-showcase]"); try { v.pause(); v.currentTime = 0; } catch (e) {} });

/* ---------- copy hash ---------- */
const copy = await page.evaluate(async () => {
  const btn = document.querySelector("[data-copy-hash]");
  btn.scrollIntoView({ block: "center" });
  btn.click();
  await new Promise((r) => setTimeout(r, 250));
  return { label: btn.textContent, cls: btn.className, hash: document.querySelector("[data-hash]").textContent.trim() };
});
check("copy button gives feedback", /Copied|Press Ctrl\+C/.test(copy.label), `${copy.label} (${copy.cls})`);
check("hash text is the release SHA-256", copy.hash === "C82222E4B628356CA3D5C90C6F2F9D8EA340913533C4A837AA76A3B42EAFF77D" && copy.cls.includes("copied"), copy.cls);

/* ---------- APK download link target exists ---------- */
const apkPath = path.join(ROOT, "website", "downloads", "Meeru-v1.0.apk");
const apkHref = await page.evaluate(() => document.querySelector('.btn-block[href$=".apk"]').getAttribute("href"));
check("download button points at existing APK", apkHref === "downloads/Meeru-v1.0.apk" && fs.existsSync(apkPath), `${apkHref} · ${fs.existsSync(apkPath) ? fs.statSync(apkPath).size + " bytes" : "missing"}`);

/* ---------- responsive overflow + dashboard scaling + nav ---------- */
const sizes = [[1920, 1080], [1280, 720], [1024, 600], [768, 1024], [390, 844], [360, 640]];
const responsive = [];
for (const [w, h] of sizes) {
  await page.setViewport({ width: w, height: h, deviceScaleFactor: 1 });
  await page.evaluate(() => window.scrollTo(0, 0));
  await sleep(350);
  const info = await page.evaluate(() => {
    const vp = document.querySelector("[data-dash-viewport]");
    const d = document.querySelector("[data-dash]");
    const r = vp.getBoundingClientRect();
    const dr = d.getBoundingClientRect();
    const toggle = document.querySelector("[data-nav-toggle]");
    const nav = document.querySelector("#site-nav");
    const offenders = [...document.querySelectorAll("body *")].filter((el) => {
      const b = el.getBoundingClientRect();
      if (!b.width || !b.height) return false;
      if (el.closest(".dash-viewport") || el.closest(".sprite")) return false;
      return b.right > window.innerWidth + 1.5 || b.left < -1.5;
    }).slice(0, 6).map((el) => el.tagName.toLowerCase() + "." + String(el.className && el.className.baseVal !== undefined ? el.className.baseVal : el.className).split(" ")[0] + "@" + Math.round(el.getBoundingClientRect().left) + ".." + Math.round(el.getBoundingClientRect().right));
    return {
      scrollW: document.documentElement.scrollWidth, innerW: window.innerWidth,
      vpW: r.width, vpH: r.height, dashW: dr.width, dashH: dr.height,
      scale: new DOMMatrixReadOnly(getComputedStyle(d).transform).a, expected: r.width / 1280,
      toggleShown: getComputedStyle(toggle).display !== "none", navShown: getComputedStyle(nav).display !== "none", offenders,
    };
  });
  responsive.push({ w, h, ...info });
  check(`no overflow at ${w}x${h}`, info.scrollW <= info.innerW + 1, `scrollWidth ${info.scrollW}/${info.innerW}${info.offenders.length ? " · " + info.offenders.join(", ") : ""}`);
  check(`dashboard fits at ${w}x${h}`, Math.abs(info.scale - info.expected) < 0.003 && Math.abs(info.dashW - info.vpW) < 2, `scale ${info.scale.toFixed(3)} · box ${info.dashW.toFixed(0)}x${info.dashH.toFixed(0)} in viewport ${info.vpW.toFixed(0)}`);
  if (w <= 1120) check(`mobile nav hidden by default at ${w}`, info.toggleShown && !info.navShown, `toggle ${info.toggleShown}, nav ${info.navShown}`);
  else check(`desktop nav visible at ${w}`, !info.toggleShown && info.navShown, `toggle ${info.toggleShown}, nav ${info.navShown}`);
}

/* ---------- mobile nav interaction at 390 ---------- */
await page.setViewport({ width: 390, height: 844, deviceScaleFactor: 1 });
await page.evaluate(() => window.scrollTo(0, 0));
await sleep(250);
const mob = await page.evaluate(async () => {
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));
  const header = document.querySelector("[data-header]");
  const toggle = document.querySelector("[data-nav-toggle]");
  const nav = document.querySelector("#site-nav");
  toggle.click(); await wait(150);
  const opened = { cls: header.classList.contains("nav-open"), exp: toggle.getAttribute("aria-expanded"), label: toggle.getAttribute("aria-label"), display: getComputedStyle(nav).display, rect: (() => { const b = nav.getBoundingClientRect(); return [Math.round(b.left), Math.round(b.top), Math.round(b.width), Math.round(b.height)]; })() };
  nav.querySelector('a[href="#themes"]').click(); await wait(300);
  const closedAfterLink = { cls: header.classList.contains("nav-open"), exp: toggle.getAttribute("aria-expanded"), hash: location.hash, scrollY: Math.round(window.scrollY) };
  toggle.click(); await wait(100);
  document.dispatchEvent(new KeyboardEvent("keydown", { key: "Escape", bubbles: true })); await wait(100);
  const closedByEsc = !header.classList.contains("nav-open");
  return { opened, closedAfterLink, closedByEsc };
});
check("mobile menu opens with aria-expanded=true", mob.opened.cls && mob.opened.exp === "true" && mob.opened.display === "flex", JSON.stringify(mob.opened));
check("mobile menu closes after tapping a link and jumps to #themes", !mob.closedAfterLink.cls && mob.closedAfterLink.exp === "false" && mob.closedAfterLink.hash === "#themes" && mob.closedAfterLink.scrollY > 500, JSON.stringify(mob.closedAfterLink));
check("Escape closes mobile menu", mob.closedByEsc);

/* ---------- requests & errors ---------- */
const external = requests.filter((u) => !u.startsWith("file:") && !u.startsWith("data:") && !u.startsWith("blob:"));
check("zero external network requests", external.length === 0, external.slice(0, 5).join(", ") || `${requests.length} local requests only`);
check("no failed requests", failedRequests.length === 0, failedRequests.slice(0, 5).join(" | "));
check("no console errors", consoleErrors.length === 0, consoleErrors.slice(0, 5).join(" | "));
check("no uncaught page errors", pageErrors.length === 0, pageErrors.slice(0, 5).join(" | "));

/* ---------- screenshots ---------- */
if (wantShots) {
  fs.mkdirSync(SHOTS, { recursive: true });
  await page.setViewport({ width: 1440, height: 900, deviceScaleFactor: 1 });
  await page.evaluate(() => {
    document.documentElement.style.scrollBehavior = "auto";
    window.scrollTo(0, 0);
    const red = document.querySelector('.theme-pill[data-set-theme="red"]');
    if (red) red.click();
  });
  await sleep(500);
  // re-run scroll pass so lazy content is loaded
  await page.evaluate(() => { document.querySelectorAll("img[loading='lazy']").forEach((i) => { i.loading = "eager"; }); });
  const h2 = await page.evaluate(() => document.documentElement.scrollHeight);
  for (let y = 0; y <= h2; y += 500) { await page.evaluate((yy) => window.scrollTo(0, yy), y); await sleep(130); }
  await sleep(500);
  for (const handle of await page.$$("img")) { try { await handle.scrollIntoView(); await sleep(60); } catch (e) { /* ignore */ } }
  await page.evaluate(() => Promise.all([...document.images].map((i) => (i.decode ? i.decode().catch(() => {}) : Promise.resolve()))));
  // For screenshots, make sure every reveal card is shown even if IntersectionObserver lagged behind the jumpy scroll.
  await page.evaluate(() => {
    document.querySelectorAll(".reveal").forEach((e) => e.classList.add("is-visible"));
    window.scrollTo(0, 0);
  });
  await sleep(900);
  await page.screenshot({ path: path.join(SHOTS, "01-hero-1440.png") });
  const sections = [["features", "02-features"], ["rituals", "03-rituals"], ["garage", "04-garage"], ["diagnostics", "05-diagnostics"], ["visualizer", "06-visualizer"], ["sport", "07-sport"], ["themes", "08-themes"], ["experience", "09-experience"], ["android-auto", "10-android-auto"], ["tour", "11-tour"], ["gallery", "12-gallery"], ["download", "13-download"], ["faq", "14-faq"]];
  for (const [id, name] of sections) {
    const el = await page.$("#" + id);
    if (!el) continue;
    await page.evaluate((sel) => { const e = document.querySelector(sel); window.scrollTo(0, e.getBoundingClientRect().top + window.scrollY - 70); }, "#" + id);
    await sleep(350);
    await el.screenshot({ path: path.join(SHOTS, name + ".png") });
  }
  const foot = await page.$("footer");
  await page.evaluate(() => window.scrollTo(0, document.documentElement.scrollHeight));
  await sleep(350);
  await foot.screenshot({ path: path.join(SHOTS, "15-footer.png") });

  // a couple of theme states
  for (const key of ["blue", "amber", "violet", "ember", "green", "classic"]) {
    await page.evaluate((k) => { window.scrollTo(0, 0); document.querySelector('.theme-pill[data-set-theme="' + k + '"]').click(); }, key);
    await sleep(550);
    await page.screenshot({ path: path.join(SHOTS, `16-hero-${key}.png`) });
  }
  await page.evaluate(() => {
    const vp = document.querySelector("[data-dash-viewport]");
    const y = vp.getBoundingClientRect().top + window.scrollY - 12;
    window.scrollTo(0, y);
    document.querySelector('.theme-pill[data-set-theme="red"]').click();
  });
  await sleep(550);
  await page.screenshot({ path: path.join(SHOTS, "17-dashboard-red.png") });
  for (const key of ["blue", "violet"]) {
    await page.evaluate((k) => { document.querySelector('.theme-pill[data-set-theme="' + k + '"]').click(); }, key);
    await sleep(550);
    await page.screenshot({ path: path.join(SHOTS, `17-dashboard-${key}.png`) });
  }
  await page.evaluate(() => document.querySelector('.theme-pill[data-set-theme="red"]').click());
  await page.evaluate(() => { document.querySelector('.theme-pill[data-set-theme="red"]').click(); });

  // mobile
  await page.setViewport({ width: 390, height: 844, deviceScaleFactor: 2 });
  await page.evaluate(() => window.scrollTo(0, 0));
  await sleep(500);
  await page.screenshot({ path: path.join(SHOTS, "20-mobile-hero.png") });
  await page.evaluate(() => document.querySelector("[data-nav-toggle]").click());
  await sleep(300);
  await page.screenshot({ path: path.join(SHOTS, "21-mobile-nav.png") });
  await page.evaluate(() => document.querySelector("[data-nav-toggle]").click());
  await page.evaluate(() => { document.querySelector("#themes").scrollIntoView(); window.scrollBy(0, -10); });
  await sleep(600);
  await page.screenshot({ path: path.join(SHOTS, "22-mobile-themes-top.png") });
  await page.evaluate(() => document.querySelector('.theme-card[data-set-theme="violet"]').scrollIntoView({ block: "start" }));
  await sleep(700);
  await page.screenshot({ path: path.join(SHOTS, "22-mobile-themes-lower.png") });
  await page.evaluate(() => document.querySelector("#download").scrollIntoView());
  await sleep(500);
  const elMobileDl = await page.$("#download");
  await elMobileDl.screenshot({ path: path.join(SHOTS, "23-mobile-download.png") });

  // tablet
  await page.setViewport({ width: 820, height: 1180, deviceScaleFactor: 1 });
  await page.evaluate(() => window.scrollTo(0, 0));
  await sleep(500);
  await page.screenshot({ path: path.join(SHOTS, "24-tablet-hero.png") });
}

await browser.close();
console.log(`\n${results.length - failures}/${results.length} checks passed${failures ? `, ${failures} FAILED` : ""}`);
process.exit(failures ? 1 : 0);
