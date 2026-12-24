/**
 * Draws the 468x60 banner for Minecraft server lists (docs/server-lists.md).
 * Run: node brand/03-website-discord/list-banner.mjs   (needs Playwright, and internet for the fonts)
 */
import { readFileSync } from "node:fs";
import { createRequire } from "node:module";
import { fileURLToPath } from "node:url";

const { chromium } = createRequire(import.meta.url)("playwright");
const LOGO = readFileSync(new URL("../01-branding/logo-mark.svg", import.meta.url), "utf8");
const OUT = fileURLToPath(new URL("server-list-banner-468x60.png", import.meta.url));

const browser = await chromium.launch();
const tab = await browser.newPage({ viewport: { width: 468, height: 60 } });
await tab.setContent(
  `<!doctype html><link href="https://fonts.googleapis.com/css2?family=Lilita+One&family=Nunito:wght@800&display=block" rel="stylesheet">
<style>*{margin:0;box-sizing:border-box}body{width:468px;height:60px;overflow:hidden;display:flex;align-items:center;gap:10px;padding:0 12px 0 8px;
background:linear-gradient(#06152A,#15508A);border-bottom:4px solid #DDF1FF;color:#fff;white-space:nowrap}
svg{width:48px;height:48px;flex:none}h1{font:400 30px/1 "Lilita One";letter-spacing:1px;text-shadow:0 2px 0 #1565C0}
div{margin-left:auto;text-align:right;font:800 14px/1.35 Nunito}b{display:block;color:#FFD54F}</style>
${LOGO}<h1>VETO SMP</h1><div>Elect a mayor. Veto the rules.<b>play.vetosmp.net</b></div>`,
  { waitUntil: "networkidle" },
);
await tab.evaluate(() => document.fonts.ready);
if (!(await tab.evaluate(() => document.fonts.check('30px "Lilita One"') && document.fonts.check("800 14px Nunito")))) throw new Error("The fonts didn't load");
if (!(await tab.evaluate(() => document.querySelector("div").getBoundingClientRect().right <= 468))) throw new Error("The text is too wide");
await tab.screenshot({ path: OUT });
await browser.close();
