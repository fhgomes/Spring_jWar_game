/**
 * Draws the app icons: node scripts/build-icons.mjs
 *
 * Needs Playwright, which is not a dependency of the project: run it where it is installed
 * (PLAYWRIGHT=<path to the module> when it is not on the usual path). The PNGs are committed.
 */
import { writeFile } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const playwright = await import(process.env.PLAYWRIGHT ? pathToFileURL(process.env.PLAYWRIGHT).href : 'playwright');
const { chromium } = playwright.default ?? playwright;
const out = path.join(path.dirname(fileURLToPath(import.meta.url)), '../public');

const sword = `
  <path d="M256 84 L278 122 V322 H234 V122 Z" fill="#f9fafb"/>
  <path d="M256 84 L278 122 V322 H256 Z" fill="#cbd5e1"/>
  <rect x="192" y="318" width="128" height="26" rx="13" fill="#eab308"/>
  <rect x="241" y="342" width="30" height="58" fill="#7f1d1d"/>
  <circle cx="256" cy="410" r="21" fill="#eab308"/>`;

/** `corner`: radius of the sheet. `size`: how much of it the drawing takes. */
const icon = (corner, size) => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512">
  <rect width="512" height="512" rx="${corner}" fill="#1a1810"/>
  <g transform="translate(256 256) scale(${size}) translate(-256 -256)">
    <circle cx="256" cy="256" r="216" fill="#14508a" stroke="#dc2626" stroke-width="20"/>
    <g fill="none" stroke="#2f74b5" stroke-width="7">
      <ellipse cx="256" cy="256" rx="92" ry="206"/>
      <path d="M50 256 H462 M78 154 H434 M78 358 H434"/>
    </g>
    <g transform="rotate(42 256 256)">${sword}</g>
    <g transform="rotate(-42 256 256)">${sword}</g>
  </g>
</svg>
`;

const rounded = icon(96, 1.04);
// Android cuts these to its own shape and iOS rounds them: nothing may touch the border.
const square = icon(0, 0.84);

await writeFile(path.join(out, 'favicon.svg'), rounded);
const browser = await chromium.launch({ args: ['--no-sandbox'] });
for (const [file, svg, px] of [
  ['icon-192.png', rounded, 192],
  ['icon-512.png', rounded, 512],
  ['icon-maskable-512.png', square, 512],
  ['apple-touch-icon.png', square, 180],
]) {
  const page = await browser.newPage({ viewport: { width: px, height: px } });
  await page.setContent(`<style>body{margin:0}svg{display:block}</style>${svg}`);
  await page.screenshot({ path: path.join(out, 'icons', file), omitBackground: true });
  await page.close();
}
await browser.close();
