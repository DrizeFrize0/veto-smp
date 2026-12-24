/** Writes in Minecraft's own font, from the game's picture of every letter. */
import type { Assets } from "./assets.js";
import type { Bitmap } from "./bitmap.js";
import { rgb } from "./bitmap.js";

interface Glyph { picture: Bitmap; x: number; y: number; w: number; h: number; up: number }

export class Font {
  private readonly glyphs = new Map<string, Glyph>();

  constructor(assets: Assets) {
    const file = assets.json("include/default", "font");
    const providers = Array.isArray(file?.providers) ? (file.providers as Record<string, unknown>[]) : [];
    for (const p of providers) {
      if (p.type !== "bitmap" || !Array.isArray(p.chars)) continue;
      const picture = assets.texture(String(p.file).replace(/\.png$/, ""));
      if (picture) this.add(picture, p.chars.map((row) => [...String(row)]), Number(p.height ?? 8), Number(p.ascent ?? 7));
    }
    if (!this.glyphs.size) {
      const ascii = assets.texture("font/ascii"); // letters sit at their ASCII number
      const rows = Array.from({ length: 16 }, (_, r) => Array.from({ length: 16 }, (_, c) => (r >= 2 && r < 8 ? String.fromCharCode(r * 16 + c) : "\0")));
      if (ascii) this.add(ascii, rows, 8, 7);
    }
  }

  private add(picture: Bitmap, rows: string[][], height: number, ascent: number): void {
    const h = Math.floor(picture.height / rows.length);
    if (h !== height) return; // only letters at normal size
    rows.forEach((row, r) => {
      const w = Math.floor(picture.width / row.length);
      row.forEach((char, c) => {
        if (char === "\0" || char === " " || this.glyphs.has(char)) return;
        let used = 0;
        for (let x = 0; x < w; x++) {
          for (let y = 0; y < h; y++) if (picture.data[((r * h + y) * picture.width + c * w + x) * 4 + 3]) used = x + 1;
        }
        if (used) this.glyphs.set(char, { picture, x: c * w, y: r * h, w: used, h, up: 7 - ascent });
      });
    });
  }

  private glyph(char: string): Glyph | undefined {
    return this.glyphs.get(char) ?? this.glyphs.get("?");
  }

  /** Width in the game's own pixels. */
  width(text: string): number {
    return [...text].reduce((sum, char) => sum + (char === " " ? 4 : (this.glyph(char)?.w ?? 0) + 1), 0);
  }

  write(out: Bitmap, text: string, x: number, y: number, scale: number, color: number, shadow = true): void {
    if (shadow) this.write(out, text, x + scale, y + scale, scale, (color & 0xfcfcfc) >> 2, false);
    let at = x;
    for (const char of text) {
      const g = char === " " ? undefined : this.glyph(char);
      if (g) {
        for (let gy = 0; gy < g.h; gy++) {
          for (let gx = 0; gx < g.w; gx++) {
            if (g.picture.data[((g.y + gy) * g.picture.width + g.x + gx) * 4 + 3]) {
              out.fill(at + gx * scale, y + (gy + g.up) * scale, scale, scale, rgb(color));
            }
          }
        }
      }
      at += (char === " " ? 4 : (g?.w ?? 0) + 1) * scale;
    }
  }

  /** Splits text so no line is wider than `max`. */
  wrap(text: string, max: number): string[] {
    const lines: string[] = [];
    let line = "";
    for (const word of text.split(" ")) {
      const next = line ? `${line} ${word}` : word;
      if (line && this.width(next) > max) {
        lines.push(line);
        line = word;
      } else {
        line = next;
      }
      while (this.width(line) > max) {
        let cut = line.length - 1;
        while (cut > 1 && this.width(line.slice(0, cut)) > max) cut--;
        lines.push(line.slice(0, cut));
        line = line.slice(cut);
      }
    }
    return [...lines, line];
  }
}
