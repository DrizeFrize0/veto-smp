/**
 * Draws the Discord panel banners (site/img/discord/*.jpg): the logo's blocky snow hills at night, with northern lights.
 * Run: node brand/03-website-discord/banners.mjs   (needs Playwright, and internet for the Lilita One font)
 * New banner: add a line below, add its name to BANNERS in bot/src/brand.ts, run this, then use it in panels.ts.
 */
import { mkdirSync, readFileSync } from "node:fs";
import { createRequire } from "node:module";
import { fileURLToPath } from "node:url";

const { chromium } = createRequire(import.meta.url)("playwright");
const ROOT = new URL("../../", import.meta.url);
const OUT = fileURLToPath(new URL("site/img/discord/", ROOT));
const LOGO = readFileSync(new URL("brand/01-branding/logo-mark.svg", ROOT), "utf8");

// name: [title, northern lights colour]. The colour matches the panel's edge colour in panels.ts.
const BANNERS = {
  verify: ["VERIFY", "#7EE2A8"],
  welcome: ["WELCOME TO VETO", "#4FC3F7"],
  rules: ["THE RULES", "#4FC3F7"],
  guide: ["SERVER GUIDE", "#4FC3F7"],
  "how-to-join": ["HOW TO JOIN", "#4FC3F7"],
  "link-account": ["LINK YOUR ACCOUNT", "#4FC3F7"],
  roles: ["PICK YOUR PINGS", "#C09BFF"],
  support: ["NEED HELP?", "#2EE6C5"],
  apply: ["JOIN THE TEAM", "#2EE6C5"],
  suggestions: ["SUGGESTIONS", "#C09BFF"],
  "town-hall": ["TOWN HALL", "#FFD54F"],
  "about-us": ["ABOUT US", "#4FC3F7"],
};
const W = 1200, H = 300;

/** Same numbers every run, so a redraw only changes what you changed. */
function seeded(seed) {
  return () => ((seed = (seed * 48271) % 2147483647) / 2147483647);
}

function hills(rand, base, spread, step, fill, snow) {
  let out = "";
  for (let x = 0; x < W; ) {
    const w = step * (1 + Math.floor(rand() * 3));
    const y = Math.round((base - rand() * spread) / 12) * 12;
    out += `<rect x="${x}" y="${y}" width="${w + 1}" height="${H - y}" fill="${fill}"/><rect x="${x}" y="${y}" width="${w + 1}" height="12" fill="${snow}"/>`;
    x += w;
  }
  return out;
}

function page(title, glow, seed) {
  const rand = seeded(seed);
  const stars = Array.from({ length: 60 }, () => {
    const s = rand() > 0.8 ? 5 : 3;
    return `<rect x="${Math.floor(rand() * W)}" y="${Math.floor(rand() * 190)}" width="${s}" height="${s}" fill="#fff" opacity="${(0.35 + rand() * 0.6).toFixed(2)}"/>`;
  }).join("");
  const lights = Array.from({ length: 40 }, (_, i) => {
    const top = 24 + Math.sin(i / 4 + seed) * 22 + rand() * 14;
    return `<rect x="${i * 30}" y="${top}" width="30" height="${110 + rand() * 60}" fill="url(#a)" opacity="${(0.3 + 0.4 * Math.abs(Math.sin(i / 5 + seed))).toFixed(2)}"/>`;
  }).join("");
  const size = title.length > 15 ? 82 : title.length > 12 ? 92 : 104;
  const depth = ["#BFE9FF", "#4FC3F7", "#1565C0"].map((c, i) => `0 ${(i + 1) * 4}px 0 ${c}`).join(",");
  return `<!doctype html><link href="https://fonts.googleapis.com/css2?family=Lilita+One&display=block" rel="stylesheet">
<style>*{margin:0}body{width:${W}px;height:${H}px;position:relative;overflow:hidden;background:#071A30}
.row{position:absolute;inset:0;display:flex;align-items:center;justify-content:center;gap:30px}
.row svg{width:160px;height:160px;flex:none}
h1{font:400 ${size}px/1 "Lilita One";color:#fff;letter-spacing:2px;white-space:nowrap;text-shadow:${depth},0 18px 0 #03101f88}</style>
<svg width="${W}" height="${H}" style="position:absolute">
<defs><linearGradient id="s" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#06152A"/><stop offset="1" stop-color="#15508A"/></linearGradient>
<linearGradient id="a" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${glow}" stop-opacity="0"/><stop offset=".35" stop-color="${glow}" stop-opacity=".75"/><stop offset="1" stop-color="${glow}" stop-opacity="0"/></linearGradient></defs>
<rect width="${W}" height="${H}" fill="url(#s)"/>${stars}${lights}
${hills(rand, 236, 70, 48, "#1B4A78", "#5E93BF")}${hills(rand, 276, 34, 60, "#0F3358", "#DDF1FF")}</svg>
<div class="row">${LOGO}<h1>${title}</h1></div>`;
}

mkdirSync(OUT, { recursive: true });
const browser = await chromium.launch();
const tab = await browser.newPage({ viewport: { width: W, height: H } });
for (const [i, [name, [title, glow]]] of Object.entries(BANNERS).entries()) {
  await tab.setContent(page(title, glow, 1000 + i * 77), { waitUntil: "networkidle" });
  await tab.evaluate(() => document.fonts.ready);
  if (!(await tab.evaluate(() => document.fonts.check('40px "Lilita One"')))) throw new Error("Lilita One didn't load");
  const fits = await tab.evaluate(() => document.querySelector("h1").getBoundingClientRect().right <= innerWidth - 30);
  if (!fits) throw new Error(`"${title}" is too wide`);
  await tab.screenshot({ path: `${OUT}${name}.jpg`, type: "jpeg", quality: 88 });
  console.log(`${name}.jpg`);
}
await browser.close();
