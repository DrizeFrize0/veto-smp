/** The pictures posted in Discord: an inventory, an ender chest, an item's tooltip. */
import type { Assets } from "./assets.js";
import { Bitmap, rgb, type Rgb } from "./bitmap.js";
import { drawIcon, type Item } from "./icons.js";
import { Font } from "./text.js";

/** One game pixel = this many picture pixels. */
const S = 3;
const SLOT = 16 * S;

export class Painter {
  private readonly font: Font;

  constructor(private readonly assets: Assets) {
    this.font = new Font(assets);
  }

  icon(item: Item, size = 96): Bitmap {
    const icon = drawIcon(this.assets, item, size);
    if (icon) return icon;
    // Nothing to draw it with (brand-new item): a tile with its first letters.
    const tile = new Bitmap(size, size);
    tile.fill(0, 0, size, size, [60, 68, 82]);
    const text = item.name.slice(0, 2).toUpperCase();
    const scale = Math.max(1, Math.floor(size / 16));
    this.font.write(tile, text, Math.floor((size - this.font.width(text) * scale) / 2), Math.floor((size - 8 * scale) / 2), scale, 0xffffff);
    return tile;
  }

  private slot(out: Bitmap, item: Item | null | undefined, x: number, y: number): void {
    if (!item) return;
    out.draw(this.icon(item, SLOT), x * S, y * S);
    if (item.damage && item.max) {
      const left = Math.max(0, 1 - item.damage / item.max);
      out.fill((x + 2) * S, (y + 13) * S, 13 * S, 2 * S, [0, 0, 0]);
      const color: Rgb = left > 0.5 ? [Math.round((1 - left) * 510), 255, 0] : [255, Math.round(left * 510), 0]; // green, yellow, red
      out.fill((x + 2) * S, (y + 13) * S, Math.round(13 * left) * S, S, color);
    }
    if (item.count > 1) {
      const text = String(item.count);
      this.font.write(out, text, (x + 17 - this.font.width(text)) * S, (y + 9) * S, S, 0xffffff);
    }
  }

  /** The inventory screen. `slots`: 0-8 hotbar, 9-35 bag, 36-39 boots to helmet, 40 off hand. */
  inventory(slots: (Item | null)[], body?: Bitmap | null): Bitmap {
    const out = new Bitmap(176 * S, 166 * S);
    const screen = this.assets.texture("gui/container/inventory");
    if (!screen) throw new Error("no inventory picture");
    out.draw(screen, 0, 0, S, { x: 0, y: 0, w: 176, h: 166 });
    this.font.write(out, "Crafting", 97 * S, 8 * S, S, 0x404040, false);
    if (body) {
      const fit = Math.min((45 * S) / body.width, (64 * S) / body.height);
      const small = body.resize(Math.round(body.width * fit), Math.round(body.height * fit));
      out.draw(small, Math.round(50.5 * S - small.width / 2), Math.round(43 * S - small.height / 2));
    }
    for (let i = 0; i < 4; i++) this.slot(out, slots[39 - i], 8, 8 + 18 * i);
    this.slot(out, slots[40], 77, 62);
    for (let i = 9; i < 36; i++) this.slot(out, slots[i], 8 + 18 * (i % 9), 84 + 18 * (Math.floor(i / 9) - 1));
    for (let i = 0; i < 9; i++) this.slot(out, slots[i], 8 + 18 * i, 142);
    return out;
  }

  /** A chest screen without the player's own inventory under it. */
  chest(title: string, slots: (Item | null)[]): Bitmap {
    const rows = Math.max(1, Math.min(6, Math.ceil(slots.length / 9)));
    const top = 17 + 18 * rows;
    const out = new Bitmap(176 * S, (top + 7) * S);
    const screen = this.assets.texture("gui/container/generic_54");
    if (!screen) throw new Error("no chest picture");
    out.draw(screen, 0, 0, S, { x: 0, y: 0, w: 176, h: top });
    out.draw(screen, 0, top * S, S, { x: 0, y: 215, w: 176, h: 7 });
    this.font.write(out, title, 8 * S, 6 * S, S, 0x404040, false);
    slots.slice(0, 54).forEach((item, i) => this.slot(out, item, 8 + 18 * (i % 9), 18 + 18 * Math.floor(i / 9)));
    return out;
  }

  /** The box you see when you point at an item. Null when it would only show the name. */
  tooltip(item: Item): Bitmap | null {
    const lines: { text: string; color: number }[] = [];
    const add = (text: string, color: number) => this.font.wrap(text, 230).forEach((part) => lines.push({ text: part, color }));
    add(item.name, item.color ?? 0xffffff);
    for (const e of item.enchants ?? []) add(e.name, e.curse ? 0xff5555 : 0xaaaaaa);
    for (const line of item.lore ?? []) add(line, 0xaa55aa);
    if (item.damage && item.max) add(`Durability: ${item.max - item.damage} / ${item.max}`, 0xffffff);
    if (!item.enchants?.length && !item.lore?.length && !(item.damage && item.max)) return null;
    const w = Math.max(...lines.map((l) => this.font.width(l.text))) + 8;
    const h = lines.length * 10 + 8;
    const out = new Bitmap(w * S, h * S);
    out.fill(S, 0, (w - 2) * S, h * S, [16, 0, 16]);
    out.fill(0, S, w * S, (h - 2) * S, [16, 0, 16]);
    for (let y = 1; y < h - 1; y++) { // purple edge, darker towards the bottom
      const fade = (y - 1) / (h - 2);
      const edge = rgb(0x5000ff).map((c, i) => Math.round(c + (rgb(0x28007f)[i]! - c) * fade)) as Rgb;
      if (y === 1 || y === h - 2) out.fill(S, y * S, (w - 2) * S, S, edge, 130);
      else for (const x of [1, w - 2]) out.fill(x * S, y * S, S, S, edge, 130);
    }
    lines.forEach((line, i) => this.font.write(out, line.text, 4 * S, (4 + i * 10 + (i ? 1 : 0)) * S, S, line.color));
    return out;
  }
}
