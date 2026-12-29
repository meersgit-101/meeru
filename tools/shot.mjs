// Quick screenshot helper: node tools/shot.mjs <file|url> <out.png> [w] [h] [dsf]
import puppeteer from 'puppeteer-core';
import path from 'node:path';

const [, , target, out, w = '1280', h = '720', dsf = '2'] = process.argv;
if (!target || !out) {
  console.error('usage: node tools/shot.mjs <file|url> <out.png> [w] [h] [dsf]');
  process.exit(1);
}
const EDGE = 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe';
const browser = await puppeteer.launch({
  executablePath: EDGE,
  headless: 'new',
  args: ['--allow-file-access-from-files', '--hide-scrollbars', '--force-color-profile=srgb', '--disable-lcd-text'],
});
const page = await browser.newPage();
await page.setViewport({ width: +w, height: +h, deviceScaleFactor: +dsf });
const url = /^(https?|file):/.test(target) ? target : 'file:///' + path.resolve(target).replace(/\\/g, '/');
await page.goto(url, { waitUntil: 'load' });
await page.evaluate(() => document.fonts.ready);
const waitMs = +(process.argv[7] || 450);
await new Promise((r) => setTimeout(r, waitMs));
await page.screenshot({ path: out, type: 'png' });
await browser.close();
console.log('shot ->', out);
