/*
 * Builds every image and video asset for website/ from the static mockup pages.
 *   node tools/build-assets.mjs            (everything)
 *   node tools/build-assets.mjs images     (skip the video encode)
 *   node tools/build-assets.mjs video      (only the video encode)
 * Requirements: Edge (headless), sharp, ffmpeg-static — all already in tools/node_modules.
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';
import { spawnSync } from 'node:child_process';
import puppeteer from 'puppeteer-core';
import sharp from 'sharp';

const require = createRequire(import.meta.url);
const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '..');
const MOCK = path.join(__dirname, 'mockups');
const SHOTS = path.join(ROOT, 'build', 'shots');
const SITE = path.join(ROOT, 'website');
const IMG = path.join(SITE, 'assets', 'img');
const VIDEO = path.join(SITE, 'assets', 'video');
const CARS = path.join(IMG, 'cars');
const EDGE = 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe';
const FFMPEG = path.join(__dirname, 'node_modules', 'ffmpeg-static', 'ffmpeg.exe');
const MeeruCars = require('./mockups/car.js');

const only = (process.argv[2] || 'all').toLowerCase();
const doImages = only === 'all' || only === 'images';
const doVideo = only === 'all' || only === 'video';

for (const d of [SHOTS, IMG, VIDEO, CARS]) fs.mkdirSync(d, { recursive: true });
const kb = (f) => (fs.statSync(f).size / 1024).toFixed(1) + ' KB';
const urlFor = (p) => 'file:///' + path.resolve(p).replace(/\\/g, '/');

/* ------------------------------------------------------------------ */
/* 1. Screenshots                                                      */
/* ------------------------------------------------------------------ */
const PAGES = [
  { name: 'home', file: 'home.html', w: 1280, h: 720, dsf: 2, wait: 500 },
  { name: 'welcome', file: 'welcome.html', w: 1280, h: 720, dsf: 2, wait: 500 },
  { name: 'goodbye', file: 'goodbye.html', w: 1280, h: 720, dsf: 2, wait: 500 },
  { name: 'garage', file: 'garage.html', w: 1280, h: 720, dsf: 2, wait: 500 },
  { name: 'diag', file: 'diag.html', w: 1280, h: 720, dsf: 2, wait: 500 },
  { name: 'viz', file: 'viz.html', w: 1280, h: 720, dsf: 2, wait: 700 },
  { name: 'sport', file: 'sport.html', w: 1280, h: 720, dsf: 2, wait: 600 },
  { name: 'lineup', file: 'lineup.html', w: 1600, h: 520, dsf: 2, wait: 500 },
  { name: 'lineup-video', file: 'lineup-video.html', w: 1280, h: 720, dsf: 2, wait: 500 },
  { name: 'intro', file: 'intro.html', w: 1280, h: 720, dsf: 2, wait: 500 },
  { name: 'outro', file: 'outro.html', w: 1280, h: 720, dsf: 2, wait: 500 },
  { name: 'og', file: 'og.html', w: 1200, h: 630, dsf: 1, wait: 1600 },
];

async function screenshotAll() {
  const browser = await puppeteer.launch({
    executablePath: EDGE,
    headless: 'new',
    args: ['--allow-file-access-from-files', '--hide-scrollbars', '--force-color-profile=srgb', '--disable-lcd-text'],
  });
  try {
    for (const p of PAGES) {
      const page = await browser.newPage();
      await page.setViewport({ width: p.w, height: p.h, deviceScaleFactor: p.dsf });
      await page.goto(urlFor(path.join(MOCK, p.file)), { waitUntil: 'load' });
      await page.evaluate(() => document.fonts && document.fonts.ready);
      // wait until mock.js has flagged ready
      await page.waitForFunction(() => document.documentElement.getAttribute('data-mock-ready') === '1', { timeout: 8000 }).catch(() => {});
      await new Promise((r) => setTimeout(r, p.wait));
      const out = path.join(SHOTS, p.name + '.png');
      await page.screenshot({ path: out, type: 'png' });
      await page.close();
      console.log('shot', p.name.padEnd(13), kb(out));
    }
  } finally {
    await browser.close();
  }
}

/* ------------------------------------------------------------------ */
/* 2. Responsive WebP + JPEG variants                                  */
/* ------------------------------------------------------------------ */
const RESPONSIVE = ['home', 'welcome', 'goodbye', 'garage', 'diag', 'viz', 'sport', 'lineup'];

async function responsive() {
  for (const name of RESPONSIVE) {
    const src = path.join(SHOTS, name + '.png');
    for (const w of [640, 1280]) {
      const base = sharp(src).resize({ width: w, kernel: 'lanczos3' });
      const webp = path.join(IMG, `${name}-${w}.webp`);
      const jpg = path.join(IMG, `${name}-${w}.jpg`);
      await base.clone().webp({ quality: w === 640 ? 80 : 82, effort: 5 }).toFile(webp);
      await base.clone().jpeg({ quality: w === 640 ? 82 : 84, mozjpeg: true }).toFile(jpg);
      console.log('img ', `${name}-${w}`.padEnd(16), 'webp', kb(webp), ' jpg', kb(jpg));
    }
  }
  // Open Graph image (1200x630)
  const ogJpg = path.join(IMG, 'og-image.jpg');
  const ogWebp = path.join(IMG, 'og-image.webp');
  await sharp(path.join(SHOTS, 'og.png')).jpeg({ quality: 86, mozjpeg: true }).toFile(ogJpg);
  await sharp(path.join(SHOTS, 'og.png')).webp({ quality: 84, effort: 5 }).toFile(ogWebp);
  console.log('img ', 'og-image', kb(ogJpg), kb(ogWebp));
}

/* ------------------------------------------------------------------ */
/* 2b. One home-dashboard shot per theme (themes section cards)        */
/* ------------------------------------------------------------------ */
const THEME_KEYS = ['red', 'blue', 'amber', 'violet', 'ember', 'green', 'classic'];

async function themeShots() {
  const browser = await puppeteer.launch({
    executablePath: EDGE,
    headless: 'new',
    args: ['--allow-file-access-from-files', '--hide-scrollbars', '--force-color-profile=srgb', '--disable-lcd-text'],
  });
  try {
    for (const th of THEME_KEYS) {
      const page = await browser.newPage();
      await page.setViewport({ width: 1280, height: 720, deviceScaleFactor: 2 });
      await page.goto(urlFor(path.join(MOCK, 'home.html')) + '?theme=' + th, { waitUntil: 'load' });
      await page.evaluate(() => document.fonts && document.fonts.ready);
      await page.waitForFunction(() => document.documentElement.getAttribute('data-mock-ready') === '1', { timeout: 8000 }).catch(() => {});
      await new Promise((r) => setTimeout(r, 400));
      const hi = path.join(SHOTS, `home-${th}.png`);
      await page.screenshot({ path: hi, type: 'png' });
      await page.close();
      for (const w of [640, 1280]) {
        const base = sharp(hi).resize({ width: w, kernel: 'lanczos3' });
        await base.clone().webp({ quality: w === 640 ? 80 : 82, effort: 5 }).toFile(path.join(IMG, `home-${th}-${w}.webp`));
        await base.clone().jpeg({ quality: w === 640 ? 82 : 84, mozjpeg: true }).toFile(path.join(IMG, `home-${th}-${w}.jpg`));
      }
      console.log('theme', th.padEnd(8), 'home-' + th + '-{640,1280}.{webp,jpg}');
    }
  } finally {
    await browser.close();
  }
}

/* ------------------------------------------------------------------ */
/* 3. Brand icons (favicon.svg + PNG icons)                            */
/* ------------------------------------------------------------------ */
const FAVICON_SVG = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">
  <defs>
    <linearGradient id="g" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0" stop-color="#FF3B4E"/><stop offset=".55" stop-color="#FF7A88"/><stop offset="1" stop-color="#FF3B4E"/>
    </linearGradient>
    <radialGradient id="bg" cx=".35" cy=".28" r=".9">
      <stop offset="0" stop-color="#26344a"/><stop offset=".62" stop-color="#2A0A0F"/><stop offset="1" stop-color="#070A0F"/>
    </radialGradient>
  </defs>
  <rect width="64" height="64" rx="15" fill="#0B1019"/>
  <circle cx="32" cy="32" r="23.5" fill="none" stroke="url(#g)" stroke-width="4.5"/>
  <circle cx="32" cy="32" r="18.5" fill="url(#bg)" stroke="rgba(255,255,255,.16)" stroke-width="1"/>
  <path d="M21.5 42V22.6h4.9L32 33.4l5.6-10.8h4.9V42h-4.6V30.6L32 41.2l-5.9-10.6V42z" fill="#fff"/>
</svg>`;

async function icons() {
  const favSvg = path.join(IMG, 'favicon.svg');
  fs.writeFileSync(favSvg, FAVICON_SVG);
  const sizes = [
    ['favicon-32.png', 32],
    ['apple-touch-icon.png', 180],
    ['icon-192.png', 192],
    ['icon-512.png', 512],
  ];
  for (const [name, size] of sizes) {
    const out = path.join(IMG, name);
    await sharp(Buffer.from(FAVICON_SVG), { density: 384 }).resize(size, size).png({ compressionLevel: 9 }).toFile(out);
    console.log('icon', name.padEnd(22), kb(out));
  }
}

/* ------------------------------------------------------------------ */
/* 4. Standalone car SVGs                                              */
/* ------------------------------------------------------------------ */
const THEME_ACCENTS = {
  red: ['#FF3B4E', '#FF7A88'],
  blue: ['#39B8FF', '#7DD8FF'],
  amber: ['#FFB020', '#FFD166'],
  violet: ['#A56BFF', '#C9A2FF'],
  ember: ['#FF6A2B', '#FF9B5C'],
  green: ['#2EE68A', '#72F5B4'],
  classic: ['#C9CED6', '#F2F5FA'],
};

function exportCars() {
  let n = 0;
  for (const [theme, [accent, glow]] of Object.entries(THEME_ACCENTS)) {
    const svg = MeeruCars.svg({
      kind: 'liftback', paint: '#D61F2C', rim: 'sport', plate: 'LEB-1234', province: 'punjab',
      accent, accentGlow: glow, lights: true, plateShow: true, id: 'hero-' + theme,
    });
    fs.writeFileSync(path.join(CARS, `civic-${theme}.svg`), svg);
    n++;
  }
  const gallery = [
    ['alto-silver', { kind: 'hatch', paint: '#B8C0CA', rim: 'sport', plate: 'LEB-1234', province: 'punjab', accent: '#39B8FF', accentGlow: '#7DD8FF' }],
    ['fortuner-black', { kind: 'suv', paint: '#101216', rim: 'sport', plate: 'KPK-771', province: 'kpk', accent: '#2EE68A', accentGlow: '#72F5B4' }],
    ['sportage-orange', { kind: 'crossover', paint: '#E0621A', rim: 'mesh', plate: 'AKD-455', province: 'sindh', accent: '#FFB020', accentGlow: '#FFD166' }],
    ['civic-white', { kind: 'sedan', paint: '#EDEFF2', rim: 'mesh', plate: 'ICT-2026', province: 'islamabad', accent: '#A56BFF', accentGlow: '#C9A2FF' }],
    ['corolla-blue', { kind: 'sedan', paint: '#122B5C', rim: 'mesh', plate: 'LEB-8080', province: 'punjab', accent: '#FF6A2B', accentGlow: '#FF9B5C' }],
    ['swift-green', { kind: 'hatch', paint: '#0F5C3A', rim: 'sport', plate: 'KHI-360', province: 'sindh', accent: '#FF3B4E', accentGlow: '#FF7A88' }],
  ];
  for (const [name, o] of gallery) {
    fs.writeFileSync(path.join(CARS, name + '.svg'), MeeruCars.svg({ ...o, lights: true, plateShow: true, id: 'car-' + name }));
    n++;
  }
  console.log('svg ', n, 'car files ->', path.relative(ROOT, CARS));
}

/* ------------------------------------------------------------------ */
/* 5. Showcase video (ffmpeg-static: zoompan + xfade → mp4/webm)       */
/* ------------------------------------------------------------------ */
const FPS = 30;
const XF = 0.5; // crossfade seconds
const SLIDES = [
  { name: 'intro', dur: 2.6, zoom: 'in', cap: 'Meeru — the offline-first head-unit launcher built for Pakistan. Version 1.0.' },
  { name: 'home', dur: 2.7, zoom: 'out', cap: 'Home dashboard: your studio car, live OBD-II tiles, weather, map and Android Auto at a glance.' },
  { name: 'welcome', dur: 2.1, zoom: 'in', cap: 'The welcome ritual greets you with a line of light, your car reveal, a chime or spoken hello.' },
  { name: 'garage', dur: 2.7, zoom: 'in', cap: 'Studio Garage: 31 Pakistani vehicles, 12 studio paints, 3 rim styles and province plates.' },
  { name: 'lineup-video', dur: 2.2, zoom: 'out', cap: 'From the Suzuki Alto to the Fortuner Legender — pick yours, or bring a photo.' },
  { name: 'diag', dur: 2.7, zoom: 'in', cap: 'Diagnostics: live telemetry, charging and heat warnings, trouble codes explained in plain language.' },
  { name: 'viz', dur: 2.3, zoom: 'out', cap: 'The music visualizer turns system audio into a 3D wave landscape — nothing is recorded.' },
  { name: 'sport', dur: 2.7, zoom: 'in', cap: 'Sport Mode times 0–60, 0–80 and 0–100 km/h runs on closed courses and makes a shareable card.' },
  { name: 'goodbye', dur: 2.1, zoom: 'in', cap: 'Switch off and the goodbye ritual shows your drive stats and blinks the headlights.' },
  { name: 'outro', dur: 2.4, zoom: 'out', cap: 'Meeru 1.0 — 14-day free trial, Android 6.0 and up. Your car. Your city. Your drive.' },
];

const vttTime = (t) => {
  const m = Math.floor(t / 60);
  const s = t - m * 60;
  return `00:${String(m).padStart(2, '0')}:${s.toFixed(3).padStart(6, '0')}`;
};

async function buildVideo() {
  const srcDir = path.join(SHOTS, 'video-src');
  fs.mkdirSync(srcDir, { recursive: true });
  for (const s of SLIDES) {
    const out = path.join(srcDir, s.name + '.png');
    await sharp(path.join(SHOTS, s.name + '.png')).resize(1280, 720, { fit: 'cover' }).png().toFile(out);
  }

  const total = SLIDES.reduce((a, s) => a + s.dur, 0) - XF * (SLIDES.length - 1);
  const inputs = [];
  const filters = [];
  SLIDES.forEach((s, i) => {
    inputs.push('-i', path.join(srcDir, s.name + '.png'));
    const frames = Math.round(s.dur * FPS);
    const z0 = 1.0, z1 = 1.058;
    const zExpr = s.zoom === 'in'
      ? `${z0}+${(z1 - z0).toFixed(4)}*on/${frames - 1}`
      : `${z1}-${(z1 - z0).toFixed(4)}*on/${frames - 1}`;
    filters.push(
      `[${i}:v]zoompan=z='${zExpr}':x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':d=${frames}:s=1280x720:fps=${FPS},` +
      `setsar=1,format=yuv420p,settb=AVTB,setpts=PTS-STARTPTS[v${i}]`
    );
  });

  // xfade chain + caption timing
  let prev = 'v0';
  let acc = SLIDES[0].dur;
  const cueStarts = [0];
  for (let i = 1; i < SLIDES.length; i++) {
    const offset = acc - XF;
    cueStarts.push(offset);
    const out = i === SLIDES.length - 1 ? 'vx' : 'x' + i;
    filters.push(`[${prev}][v${i}]xfade=transition=fade:duration=${XF}:offset=${offset.toFixed(3)}[${out}]`);
    prev = out;
    acc = offset + SLIDES[i].dur;
  }
  const fadeOut = Math.max(0, total - 0.55);
  filters.push(`[${prev}]fade=t=in:st=0:d=0.35,fade=t=out:st=${fadeOut.toFixed(3)}:d=0.5,format=yuv420p[vout]`);
  const graph = filters.join(';');
  const graphFile = path.join(srcDir, 'graph.txt');
  fs.writeFileSync(graphFile, graph);

  const mp4 = path.join(VIDEO, 'showcase.mp4');
  const webm = path.join(VIDEO, 'showcase.webm');

  const run = (label, args) => {
    const t0 = Date.now();
    const r = spawnSync(FFMPEG, args, { stdio: ['ignore', 'ignore', 'pipe'], maxBuffer: 64 * 1024 * 1024 });
    if (r.status !== 0) {
      console.error(r.stderr.toString().slice(-3000));
      throw new Error(label + ' failed with status ' + r.status);
    }
    console.log(label, 'done in', ((Date.now() - t0) / 1000).toFixed(1) + 's');
  };

  const base = ['-y', '-hide_banner', '-loglevel', 'error', ...inputs, '-filter_complex_script', graphFile, '-map', '[vout]', '-an', '-r', String(FPS), '-t', total.toFixed(3)];

  run('mp4 ', [...base, '-c:v', 'libx264', '-preset', 'slow', '-crf', '28', '-pix_fmt', 'yuv420p', '-profile:v', 'high', '-level', '3.1', '-movflags', '+faststart', '-g', '60', mp4]);
  run('webm', [...base, '-c:v', 'libvpx-vp9', '-crf', '40', '-b:v', '0', '-deadline', 'good', '-cpu-used', '2', '-row-mt', '1', '-pix_fmt', 'yuv420p', '-g', '60', webm]);

  console.log('vid ', 'showcase.mp4 ', kb(mp4));
  console.log('vid ', 'showcase.webm', kb(webm));

  // Poster frame (from the intro slide, 1.1 s in)
  const poster = path.join(VIDEO, 'showcase-poster.jpg');
  const pr = spawnSync(FFMPEG, ['-y', '-hide_banner', '-loglevel', 'error', '-ss', '1.1', '-i', mp4, '-frames:v', '1', '-q:v', '3', poster], { stdio: 'inherit' });
  if (pr.status !== 0) throw new Error('poster failed');
  await sharp(poster).webp({ quality: 84, effort: 5 }).toFile(path.join(VIDEO, 'showcase-poster.webp'));
  console.log('vid ', 'poster', kb(poster));

  // Captions (WebVTT), timed to the slide starts
  const cues = SLIDES.map((s, i) => {
    const start = cueStarts[i] + (i === 0 ? 0.1 : 0.25);
    const end = i === SLIDES.length - 1 ? total : cueStarts[i] + s.dur - 0.1;
    return `${i + 1}\n${vttTime(start)} --> ${vttTime(end)}\n${s.cap}\n`;
  });
  const vtt = 'WEBVTT\nKind: captions\nLanguage: en\n\n' + cues.join('\n');
  fs.writeFileSync(path.join(VIDEO, 'showcase.en.vtt'), vtt);
  console.log('vid ', 'captions + poster written · total', total.toFixed(2) + 's');
}

/* ------------------------------------------------------------------ */
const t0 = Date.now();
if (only === 'themes') {
  await themeShots();
} else if (doImages) {
  await screenshotAll();
  await responsive();
  await themeShots();
  await icons();
  exportCars();
}
if (doVideo) {
  if (!fs.existsSync(path.join(SHOTS, 'intro.png'))) await screenshotAll();
  await buildVideo();
}
console.log(`\nAll done in ${((Date.now() - t0) / 1000).toFixed(1)}s`);
