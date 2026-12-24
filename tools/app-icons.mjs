// Draws the program icons for Windows, Linux, Mac and iPhone from the same shapes as the Android icon
// (app/src/main/res/drawable/ic_launcher_foreground.xml). Run: node tools/app-icons.mjs
import { createRequire } from "node:module";
import { writeFileSync, mkdirSync } from "node:fs";
import { execSync } from "node:child_process";

let playwright;
try {
  playwright = createRequire(import.meta.url)("playwright");
} catch {
  playwright = createRequire(`${execSync("npm root -g").toString().trim()}/`)("playwright");
}

const out = new URL("../packaging/icons/", import.meta.url);
mkdirSync(out, { recursive: true });

// The middle of the 108 x 108 Android drawing. Android itself only shows about the middle 72.
const mark = `
  <circle cx="43" cy="36" r="8" fill="#FFFFFF"/><circle cx="65" cy="36" r="8" fill="#A9DDCD"/>
  <g fill="none" stroke-width="7" stroke-linecap="round">
    <path stroke="#FFFFFF" d="M31,66C31,54 36,50 43,50C54,50 54,72 65,72"/>
    <path stroke="#A9DDCD" d="M77,66C77,54 72,50 65,50C61,50 58.4,52.8 56.4,56.4M51.6,65.6C49.6,69.2 47,72 43,72"/>
  </g>`;

// margin and radius are parts of the whole width.
const icon = (size, margin, radius) => `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 1 1">
  <rect x="${margin}" y="${margin}" width="${1 - 2 * margin}" height="${1 - 2 * margin}" rx="${radius}" fill="#1F5A41"/>
  <svg x="${margin}" y="${margin}" width="${1 - 2 * margin}" height="${1 - 2 * margin}" viewBox="20 16 68 68">${mark}</svg></svg>`;

const browser = await playwright.chromium.launch();
const page = await browser.newPage();
async function png(size, margin, radius) {
  await page.setViewportSize({ width: size, height: size });
  await page.setContent(`<style>*{margin:0}svg{display:block}</style>${icon(size, margin, radius)}`);
  return page.screenshot({ omitBackground: radius > 0 });
}

const flat = (size) => png(size, 0.03, 0.2);
const mac = (size) => png(size, 100 / 1024, 185 / 1024); // Apple's grid: 824 of 1024, with room for the shadow

writeFileSync(new URL("linux.png", out), await flat(512));
writeFileSync(new URL("ios-1024.png", out), await png(1024, 0, 0));

// .ico: a small table of contents, then one PNG for each size.
const sizes = [16, 24, 32, 48, 64, 128, 256];
const pictures = [];
for (const size of sizes) pictures.push(await flat(size));
const head = Buffer.alloc(6 + 16 * sizes.length);
head.writeUInt16LE(1, 2);
head.writeUInt16LE(sizes.length, 4);
let at = head.length;
sizes.forEach((size, i) => {
  const p = 6 + 16 * i;
  head[p] = head[p + 1] = size % 256;
  head.writeUInt16LE(1, p + 4);
  head.writeUInt16LE(32, p + 6);
  head.writeUInt32LE(pictures[i].length, p + 8);
  head.writeUInt32LE(at, p + 12);
  at += pictures[i].length;
});
writeFileSync(new URL("windows.ico", out), Buffer.concat([head, ...pictures]));

// .icns: "icns", total length, then a four letter type, a length and a PNG for each size.
const parts = [];
for (const [type, size] of [["ic11", 32], ["ic12", 64], ["ic07", 128], ["ic13", 256], ["ic08", 256], ["ic14", 512], ["ic09", 512], ["ic10", 1024]]) {
  const picture = await mac(size);
  const top = Buffer.alloc(8);
  top.write(type, "ascii");
  top.writeUInt32BE(picture.length + 8, 4);
  parts.push(top, picture);
}
const body = Buffer.concat(parts);
const start = Buffer.alloc(8);
start.write("icns", "ascii");
start.writeUInt32BE(body.length + 8, 4);
writeFileSync(new URL("mac.icns", out), Buffer.concat([start, body]));

await browser.close();
