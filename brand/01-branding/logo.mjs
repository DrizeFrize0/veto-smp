/**
 * Draws the Veto SMP logo ("Crowned V", picked by jado 22 Dec 2026) and every file made from it.
 * Run: node brand/01-branding/logo.mjs   (needs Playwright, and internet for the Lilita One font)
 * The mark is pixel art on a 32x32 grid, so sizes that are a multiple of 32 are perfectly sharp.
 * After changing it, also run: node brand/03-website-discord/banners.mjs
 * and, for the resource pack: python3 resourcepack/hud_themes.py --use clean, then python3 resourcepack/build.py
 */
import { copyFileSync, writeFileSync } from "node:fs";
import { createRequire } from "node:module";
import { fileURLToPath } from "node:url";

const { chromium } = createRequire(import.meta.url)("playwright");
const ROOT = new URL("../../", import.meta.url);
const at = (path) => fileURLToPath(new URL(path, ROOT));

const C = {
  navy: "#0B2A4A", deep: "#0B3B66", royal: "#1565C0", tile: "#4FA3D9", sky: "#4FC3F7", ice: "#BFE9FF", white: "#FFFFFF",
  gold: "#FFD54F", goldDark: "#C9A227", goldLight: "#FFF0B3", night: "#030B18",
};
const GRID = 32;

/** One pixel of navy around everything, so it reads on any background. */
function outlined(px) {
  for (const key of Object.keys(px)) {
    const [x, y] = key.split(",").map(Number);
    for (let dx = -1; dx <= 1; dx++) for (let dy = -1; dy <= 1; dy++) px[`${x + dx},${y + dy}`] ??= C.navy;
  }
  return px;
}

/** The mark as { "x,y": colour } on the 32x32 grid. */
function markPixels() {
  const px = {};
  const set = (x, y, colour) => (px[`${x},${y}`] = colour);

  // The V: 18 rows, each arm 8 wide, lit from the left, darker at the tip.
  for (let y = 0; y < 18; y++) {
    const slide = Math.floor(y * 0.56);
    for (let i = 0; i < 8; i++) {
      const left = 4 + slide + i, right = GRID - 1 - left;
      if (left < GRID / 2) {
        set(left, 12 + y, i < 2 ? C.white : y > 11 ? C.sky : C.ice);
        set(right, 12 + y, i < 2 ? C.tile : y > 11 ? C.royal : C.sky);
      }
    }
  }
  // The mayor's crown, with a royal gem in the middle and two pearls.
  const crown = [
    "#.....##.....#",
    "##...####...##",
    "###.######.###",
    "######oo######",
    "##*###oo###*##",
    "##############",
    "______________",
  ];
  crown.forEach((row, y) => [...row].forEach((c, x) => {
    const colour = { "#": x < 2 ? C.goldLight : C.gold, _: C.goldDark, o: C.royal, "*": C.white }[c];
    if (colour) set(9 + x, 3 + y, colour);
  }));
  return outlined(px);
}

/** A smaller drawing of the same mark (22 wide, 24 tall) for the in-game scoreboard, where 32 rows don't fit. */
function smallMarkPixels() {
  const px = {};
  for (let y = 0; y < 14; y++) {
    const slide = Math.floor(y * 0.56);
    for (let i = 0; i < 6; i++) {
      const left = 1 + slide + i, right = 21 - left;
      if (left < 11) {
        px[`${left},${9 + y}`] = i < 1 ? C.white : y > 8 ? C.sky : C.ice;
        px[`${right},${9 + y}`] = i < 1 ? C.tile : y > 8 ? C.royal : C.sky;
      }
    }
  }
  ["#...##...#", "##.####.##", "####oo####", "##########", "__________"].forEach((row, y) => [...row].forEach((c, x) => {
    const colour = { "#": x < 1 ? C.goldLight : C.gold, _: C.goldDark, o: C.royal }[c];
    if (colour) px[`${6 + x},${2 + y}`] = colour;
  }));
  return outlined(px);
}

/** { "x,y": colour } to one SVG path per colour. */
function paths(px) {
  const byColour = {};
  for (const [key, colour] of Object.entries(px)) (byColour[colour] ??= []).push(key.split(",").map(Number));
  return Object.entries(byColour).map(([colour, list]) => {
    list.sort((a, b) => a[1] - b[1] || a[0] - b[0]);
    let d = "";
    for (let i = 0; i < list.length; ) {
      const [x, y] = list[i];
      let w = 1;
      while (list[i + w]?.[1] === y && list[i + w][0] === x + w) w++;
      d += `M${x} ${y}h${w}v1h-${w}z`;
      i += w;
    }
    return `<path fill="${colour}" d="${d}"/>`;
  }).join("");
}

const MARK = paths(markPixels());
const svg = (size) => `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 ${GRID} ${GRID}" shape-rendering="crispEdges">${MARK}</svg>`;

const LETTERS = {
  V: ["##...##", "##...##", "##...##", ".##.##.", ".##.##.", "..###..", "...#..."],
  E: ["######", "######", "##....", "#####.", "##....", "######", "######"],
  T: ["######", "######", "..##..", "..##..", "..##..", "..##..", "..##.."],
  O: [".####.", "######", "##..##", "##..##", "##..##", "######", ".####."],
  S: ["#####", "##...", "#####", "...##", "#####"],
  M: ["##.##", "#####", "#.#.#", "#...#", "#...#"],
  P: ["####.", "##.##", "####.", "##...", "##..."],
};
/** Blocky 3D lettering: outline, royal side, then the lit face. */
function lettering(word, x0, y0, unit, depth, face) {
  const layers = ["", "", ""];
  let x = x0;
  for (const letter of word) {
    LETTERS[letter].forEach((row, r) => [...row].forEach((c, i) => {
      if (c !== "#") return;
      const X = x + i * unit, Y = y0 + r * unit, o = unit / 2;
      layers[0] += `<rect x="${X - o}" y="${Y - o}" width="${unit + 2 * o}" height="${unit + depth + 2 * o}" fill="${C.night}"/>`;
      layers[1] += `<rect x="${X}" y="${Y}" width="${unit}" height="${unit + depth}" fill="${C.royal}"/>`;
      layers[2] += `<rect x="${X}" y="${Y}" width="${unit}" height="${unit}" fill="${face(r)}"/>`;
    }));
    x += (LETTERS[letter][0].length + 1) * unit;
  }
  return { art: layers.join(""), right: x - unit };
}
const iceFace = (r) => (r < 1 ? C.white : r < 4 ? C.ice : C.sky);
const goldFace = (r) => (r < 1 ? C.goldLight : C.gold);

/** VETO over SMP. */
function stacked(height) {
  const veto = lettering("VETO", 12, 12, 22, 14, iceFace);
  const smp = lettering("SMP", 12, 212, 14, 8, goldFace);
  const w = veto.right + 12, h = 300;
  return `<svg height="${height}" width="${(height * w) / h}" viewBox="0 0 ${w} ${h}" shape-rendering="crispEdges">${veto.art}${smp.art}</svg>`;
}
/** VETO SMP on one line. */
function oneLine(height) {
  const veto = lettering("VETO", 12, 12, 22, 14, iceFace);
  const smp = lettering("SMP", veto.right + 44, 56, 22, 14, goldFace);
  const w = smp.right + 12, h = 192;
  return `<svg height="${height}" width="${(height * w) / h}" viewBox="0 0 ${w} ${h}" shape-rendering="crispEdges">${veto.art}${smp.art}</svg>`;
}
const lockup = (size) => `<div style="display:flex;align-items:center;gap:${size * 0.1}px">${svg(size)}${stacked(size * 0.86)}</div>`;

/** Same numbers every run, so a redraw only changes what you changed. */
function seeded(seed) {
  return () => ((seed = (seed * 48271) % 2147483647) / 2147483647);
}
/** The Polar Night scene from the website: stars, northern lights, blocky snow hills. */
function scene(w, h, seed) {
  const rand = seeded(seed);
  let out = "";
  for (let i = 0; i < 90; i++) {
    const s = rand() > 0.8 ? 5 : 3;
    out += `<rect x="${Math.floor(rand() * w)}" y="${Math.floor(rand() * h * 0.6)}" width="${s}" height="${s}" fill="#fff" opacity="${(0.3 + rand() * 0.6).toFixed(2)}"/>`;
  }
  for (let i = 0; i * 30 < w; i++) {
    out += `<rect x="${i * 30}" y="${h * 0.06 + Math.sin(i / 4) * h * 0.06}" width="31" height="${h * (0.36 + rand() * 0.14)}" fill="url(#a)" opacity="${(0.25 + 0.4 * Math.abs(Math.sin(i / 5))).toFixed(2)}"/>`;
  }
  for (const [base, spread, step, fill, snow] of [[0.8, 0.2, 48, "#1B4A78", "#5E93BF"], [0.93, 0.1, 60, "#0F3358", "#DDF1FF"]]) {
    for (let x = 0; x < w; ) {
      const bw = step * (1 + Math.floor(rand() * 3)), y = Math.round((h * (base - rand() * spread)) / 12) * 12;
      out += `<rect x="${x}" y="${y}" width="${bw + 1}" height="${h - y}" fill="${fill}"/><rect x="${x}" y="${y}" width="${bw + 1}" height="12" fill="${snow}"/>`;
      x += bw;
    }
  }
  return `<svg width="${w}" height="${h}" style="position:absolute;inset:0"><defs>
<linearGradient id="s" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#06152A"/><stop offset="1" stop-color="#15508A"/></linearGradient>
<linearGradient id="a" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${C.sky}" stop-opacity="0"/><stop offset=".35" stop-color="${C.sky}" stop-opacity=".6"/><stop offset="1" stop-color="${C.sky}" stop-opacity="0"/></linearGradient></defs>
<rect width="${w}" height="${h}" fill="url(#s)"/>${out}</svg>`;
}
const pill = (text, size) => `<div style="font:400 ${size}px/1 'Lilita One';letter-spacing:.06em;color:#fff;background:${C.royal};padding:.5em .8em;border-radius:.4em">${text}</div>`;
const column = (...parts) => `<div style="position:relative;display:flex;flex-direction:column;align-items:center;gap:22px">${parts.join("")}</div>`;
const tile = `linear-gradient(${C.royal}, ${C.deep})`;

const browser = await chromium.launch();
const tab = await browser.newPage();
async function shot(file, w, h, body, { background = "transparent", type = "png" } = {}) {
  await tab.setViewportSize({ width: w, height: h });
  await tab.setContent(`<!doctype html><link href="https://fonts.googleapis.com/css2?family=Lilita+One&display=block" rel="stylesheet">
<style>*{margin:0;box-sizing:border-box}svg{display:block;flex:none}body{width:${w}px;height:${h}px;overflow:hidden;position:relative;display:flex;align-items:center;justify-content:center;background:${background}}</style>${body}`, { waitUntil: "networkidle" });
  if (body.includes("Lilita") && !(await tab.evaluate(() => document.fonts.ready.then(() => document.fonts.check('40px "Lilita One"'))))) throw new Error("Lilita One didn't load");
  await tab.screenshot({ path: at(file), type, omitBackground: background === "transparent", ...(type === "jpeg" && { quality: 90 }) });
  console.log(file);
}

for (const file of ["brand/01-branding/logo-mark.svg", "site/img/logo-mark.svg", "site/favicon.svg"]) writeFileSync(at(file), svg(512) + "\n");
const B = "brand/01-branding/";
await shot(`${B}logo-mark-512-transparent.png`, 512, 512, svg(512));
await shot(`${B}server-icon.png`, 64, 64, svg(64), { background: tile });
copyFileSync(at(`${B}server-icon.png`), at("infra/server/server-icon.png"));
// Discord and phones crop icons to a circle, so these keep some room around the mark.
await shot(`${B}server-icon-512-discord-icon.png`, 512, 512, svg(416), { background: tile });
await shot("site/img/icon-512.png", 512, 512, svg(416), { background: tile });
await shot("site/img/icon-192.png", 192, 192, svg(160), { background: tile });
await shot("site/img/apple-touch-icon.png", 180, 180, svg(160), { background: tile });
await shot(`${B}logo-lockup-transparent.png`, 1240, 432, lockup(416));
await shot(`${B}logo-lockup-on-ice.png`, 1360, 560, lockup(416), { background: C.ice });
await shot(`${B}wordmark-transparent.png`, 2116, 384, oneLine(384));
await shot(`${B}website-hero-1920x600.png`, 1920, 600, scene(1920, 600, 11) + column(lockup(320), pill("PLAY.VETOSMP.NET", 30)));
await shot(`${B}discord-banner-960x540.png`, 960, 540, scene(960, 540, 23) + column(lockup(256), pill("PLAY.VETOSMP.NET", 26)));
await shot("site/img/og.jpg", 960, 540, scene(960, 540, 23) + column(lockup(256), pill("SEASON 1 · 1 JAN 2027", 26)), { type: "jpeg" });

// Resource pack: drawn at exact pixel sizes (2 picture pixels = 1 Minecraft GUI pixel), never scaled.
/** Mark on the left, VETO over SMP on the right. `unit` = pixels per block of the VETO letters (even number). */
function packLockup(file, mark, markW, markH, unit, smpUnit, gap) {
  const o = unit / 2, x = markW + gap + o;
  const vetoH = 7 * unit + unit / 2, smpH = 5 * smpUnit + smpUnit / 2;
  const h = Math.max(markH, o + vetoH + o + smpUnit + smpH + smpUnit), top = Math.floor((h - (o + vetoH + o + smpUnit + smpH + smpUnit)) / 2) + o;
  const veto = lettering("VETO", x, top, unit, unit / 2, iceFace);
  const smp = lettering("SMP", x, top + vetoH + o + smpUnit, smpUnit, smpUnit / 2, goldFace);
  const w = veto.right + o;
  return shot(file, w, h, `<svg width="${w}" height="${h}" viewBox="0 0 ${w} ${h}" shape-rendering="crispEdges"><g transform="translate(0 ${Math.floor((h - markH) / 2)})">${mark}</g>${veto.art}${smp.art}</svg>`);
}
const small = `<g transform="scale(2)">${paths(smallMarkPixels())}</g>`;
const big = `<g transform="translate(-6 -4) scale(2)">${MARK}</g>`;
await packLockup("resourcepack/art/logo-scoreboard.png", small, 44, 48, 4, 2, 6);
await packLockup("resourcepack/art/logo-tab.png", big, 52, 58, 6, 4, 8);
await shot("resourcepack/src/assets/vetosmp/textures/font/logo.png", 32, 32, svg(32));
copyFileSync(at(`${B}server-icon.png`), at("resourcepack/src/pack.png"));
await browser.close();
