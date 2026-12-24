/** A small picture made of pixels. Everything here is pixel art, so no drawing library is needed. */
import { PNG } from "pngjs";

export type Rgb = [number, number, number];
export const rgb = (value: number): Rgb => [(value >> 16) & 255, (value >> 8) & 255, value & 255];

export class Bitmap {
  constructor(readonly width: number, readonly height: number, readonly data: Uint8Array = new Uint8Array(width * height * 4)) {}

  static fromPng(file: Buffer): Bitmap {
    const png = PNG.sync.read(file);
    return new Bitmap(png.width, png.height, png.data);
  }

  toPng(): Buffer {
    const png = new PNG({ width: this.width, height: this.height });
    png.data = Buffer.from(this.data.buffer, this.data.byteOffset, this.data.length);
    return PNG.sync.write(png);
  }

  /** Paints one pixel over what's there. Outside the picture = ignored. */
  blend(x: number, y: number, r: number, g: number, b: number, a = 255): void {
    if (a === 0 || x < 0 || y < 0 || x >= this.width || y >= this.height) return;
    const i = (y * this.width + x) * 4;
    const d = this.data;
    const under = (d[i + 3]! / 255) * (1 - a / 255);
    const out = a / 255 + under;
    d[i] = (r * (a / 255) + d[i]! * under) / out;
    d[i + 1] = (g * (a / 255) + d[i + 1]! * under) / out;
    d[i + 2] = (b * (a / 255) + d[i + 2]! * under) / out;
    d[i + 3] = out * 255;
  }

  fill(x: number, y: number, w: number, h: number, [r, g, b]: Rgb, a = 255): void {
    for (let py = y; py < y + h; py++) for (let px = x; px < x + w; px++) this.blend(px, py, r, g, b, a);
  }

  /** Copies part of `from`, blown up by a whole number so pixels stay sharp. */
  draw(from: Bitmap, x: number, y: number, scale = 1, area = { x: 0, y: 0, w: from.width, h: from.height }): void {
    for (let sy = 0; sy < area.h; sy++) {
      for (let sx = 0; sx < area.w; sx++) {
        const i = ((area.y + sy) * from.width + area.x + sx) * 4;
        const a = from.data[i + 3]!;
        if (a) this.fill(x + sx * scale, y + sy * scale, scale, scale, [from.data[i]!, from.data[i + 1]!, from.data[i + 2]!], a);
      }
    }
  }

  /** Any new size, averaging the pixels that fall together. For shrinking. */
  resize(width: number, height: number): Bitmap {
    const out = new Bitmap(width, height);
    for (let y = 0; y < height; y++) {
      const y0 = Math.floor((y * this.height) / height);
      const y1 = Math.max(y0 + 1, Math.floor(((y + 1) * this.height) / height));
      for (let x = 0; x < width; x++) {
        const x0 = Math.floor((x * this.width) / width);
        const x1 = Math.max(x0 + 1, Math.floor(((x + 1) * this.width) / width));
        let r = 0, g = 0, b = 0, a = 0;
        for (let sy = y0; sy < y1; sy++) {
          for (let sx = x0; sx < x1; sx++) {
            const i = (sy * this.width + sx) * 4;
            const alpha = this.data[i + 3]!;
            r += this.data[i]! * alpha; g += this.data[i + 1]! * alpha; b += this.data[i + 2]! * alpha; a += alpha;
          }
        }
        if (a) out.data.set([r / a, g / a, b / a, a / ((y1 - y0) * (x1 - x0))], (y * width + x) * 4);
      }
    }
    return out;
  }
}
