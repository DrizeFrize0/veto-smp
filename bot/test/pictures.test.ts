import { createHash } from "node:crypto";
import { existsSync, mkdtempSync, readFileSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { crc32, deflateRawSync } from "node:zlib";
import { afterEach, describe, expect, it, vi } from "vitest";
import { parseShares, shareCard, usePainter } from "../src/features/pictures.js";
import { Assets, FolderSource, JarFile, downloadGame } from "../src/render/assets.js";
import { Bitmap } from "../src/render/bitmap.js";
import { Painter } from "../src/render/cards.js";
import { drawIcon } from "../src/render/icons.js";

const paint = (w: number, h: number, color: [number, number, number]) => {
  const b = new Bitmap(w, h);
  b.fill(0, 0, w, h, color);
  return b.toPng();
};
const json = (value: unknown) => Buffer.from(JSON.stringify(value));
const A = "assets/minecraft/";
/** A tiny made-up game file: a red flat item, a green block, a font of solid squares, both screens. */
const FILES: Record<string, Buffer> = {
  [`${A}items/ruby.json`]: json({ model: { type: "minecraft:model", model: "minecraft:item/ruby" } }),
  [`${A}models/item/ruby.json`]: json({ parent: "minecraft:item/generated", textures: { layer0: "minecraft:item/ruby" } }),
  [`${A}textures/item/ruby.png`]: paint(16, 16, [200, 0, 0]),
  [`${A}items/moss.json`]: json({
    model: { type: "minecraft:condition", on_true: {}, on_false: { type: "minecraft:select", property: "minecraft:display_context", cases: [{ when: ["gui"], model: { type: "minecraft:model", model: "block/moss" } }] } },
  }),
  [`${A}models/block/moss.json`]: json({
    textures: { all: "block/moss" }, display: { gui: { rotation: [30, 225, 0], scale: [0.625, 0.625, 0.625] } },
    elements: [{ from: [0, 0, 0], to: [16, 16, 16], faces: Object.fromEntries(["north", "south", "east", "west", "up", "down"].map((s) => [s, { texture: "#all" }])) }],
  }),
  [`${A}textures/block/moss.png`]: paint(16, 16, [0, 200, 0]),
  [`${A}textures/font/ascii.png`]: paint(128, 128, [255, 255, 255]),
  [`${A}textures/gui/container/inventory.png`]: paint(256, 256, [198, 198, 198]),
  [`${A}textures/gui/container/generic_54.png`]: paint(256, 256, [198, 198, 198]),
  [`${A}lang/en_us.json`]: json({}),
};

function writeJar(): string {
  const parts: Buffer[] = [];
  const list: Buffer[] = [];
  let offset = 0;
  for (const [name, data] of Object.entries(FILES)) {
    const packed = deflateRawSync(data);
    const common = Buffer.alloc(26);
    common.writeUInt16LE(20, 0);
    common.writeUInt16LE(8, 4);
    common.writeUInt32LE(crc32(data), 10);
    common.writeUInt32LE(packed.length, 14);
    common.writeUInt32LE(data.length, 18);
    common.writeUInt16LE(name.length, 22);
    parts.push(Buffer.from([0x50, 0x4b, 3, 4]), common, Buffer.from(name), packed);
    const tail = Buffer.alloc(14);
    tail.writeUInt32LE(offset, 10);
    list.push(Buffer.from([0x50, 0x4b, 1, 2, 20, 0]), common, tail, Buffer.from(name));
    offset += 30 + name.length + packed.length;
  }
  const directory = Buffer.concat(list);
  const end = Buffer.alloc(22);
  end.write("PK\x05\x06", "latin1");
  end.writeUInt32LE(directory.length, 12);
  end.writeUInt32LE(offset, 16);
  const file = join(mkdtempSync(join(tmpdir(), "veto-jar-")), "game.jar");
  writeFileSync(file, Buffer.concat([...parts, directory, end]));
  return file;
}

const jar = new JarFile(writeJar());
const assets = new Assets([jar]);
const ruby = { id: "minecraft:ruby", name: "Ruby", count: 1 };
const pixel = (b: Bitmap, x: number, y: number) => [...b.data.slice((y * b.width + x) * 4, (y * b.width + x) * 4 + 4)];

describe("reading the game file", () => {
  it("unpacks what it needs, skips the rest, and refuses files that aren't jars", () => {
    expect(jar.read(`${A}items/ruby.json`)).toEqual(FILES[`${A}items/ruby.json`]);
    expect(jar.read(`${A}lang/en_us.json`)).toBeNull();
    const bad = join(mkdtempSync(join(tmpdir(), "veto-bad-")), "x.jar");
    writeFileSync(bad, "nope");
    expect(() => new JarFile(bad)).toThrow("not a jar");
  });

  it("draws Veto's own items from our resource pack", () => {
    const pack = new FolderSource(new URL("../../resourcepack/src", import.meta.url).pathname);
    const trophy = { id: "minecraft:paper", model: "vetosmp:trophy_gold", name: "Gold Trophy", count: 1 };
    expect(drawIcon(new Assets([pack]), trophy, 48)).not.toBeNull();
  });
});

describe("icons", () => {
  it("draws flat items edge to edge", () => {
    expect(pixel(drawIcon(assets, ruby, 48)!, 0, 0)).toEqual([200, 0, 0, 255]);
  });

  it("draws blocks in 3D: see-through corners, a bright top and darker sides", () => {
    const icon = drawIcon(assets, { ...ruby, id: "minecraft:moss" }, 48)!;
    expect(pixel(icon, 0, 0)[3]).toBe(0);
    const [top, left, right] = [pixel(icon, 24, 12), pixel(icon, 12, 30), pixel(icon, 36, 30)];
    expect(top).toEqual([0, 200, 0, 255]);
    expect(left[1]).toBeLessThan(200);
    expect(right[1]).toBeLessThan(200);
    expect(left[1]).not.toBe(right[1]);
  });

  it("makes a letter tile for an item it has no picture of", () => {
    const thing = { ...ruby, id: "minecraft:from_the_future" };
    expect(drawIcon(assets, thing, 48)).toBeNull();
    expect(pixel(new Painter(assets).icon(thing), 0, 0)[3]).toBe(255);
  });
});

describe("cards", () => {
  afterEach(() => { usePainter(null); vi.unstubAllGlobals(); });
  const slots = Array.from({ length: 41 }, (_, i) => (i === 0 ? { ...ruby, count: 5 } : null));

  it("puts the hotbar at the bottom of the inventory picture", () => {
    const p = new Painter(assets).inventory(slots);
    expect([p.width, p.height]).toEqual([528, 498]);
    expect(pixel(p, 9 * 3, 143 * 3)).toEqual([200, 0, 0, 255]);
    expect(pixel(p, 27 * 3, 143 * 3)).toEqual([198, 198, 198, 255]);
  });

  it("posts pictures when it can", async () => {
    usePainter(new Painter(assets));
    vi.stubGlobal("fetch", async () => { throw new Error("offline"); }); // the player's body is optional
    const inv = await shareCard({ kind: "inv", slots }, "Bob", "https://x.invalid", 0);
    expect(inv.files.map((f) => f.name)).toEqual(["inv0.png"]);
    expect(inv.embed.toJSON().image!.url).toBe("attachment://inv0.png");
    const plain = await shareCard({ kind: "item", item: ruby }, "Bob", undefined, 1);
    expect(plain.files.map((f) => f.name)).toEqual(["item1.png"]); // nothing extra to say, so no tooltip
    const sword = await shareCard({ kind: "item", item: { ...ruby, enchants: [{ name: "Sharpness V" }] } }, "Bob", undefined, 0);
    expect(sword.files.map((f) => f.name)).toEqual(["item0.png", "tooltip0.png"]);
  });

  it("says it in words until the pictures are ready", async () => {
    const inv = await shareCard({ kind: "inv", slots }, "Bob", undefined, 0);
    expect(inv.files).toEqual([]);
    expect(inv.embed.toJSON().description).toBe("5x Ruby");
    const item = await shareCard({ kind: "item", item: { ...ruby, enchants: [{ name: "Sharpness V" }], damage: 1, max: 10 } }, "Bob", undefined, 0);
    expect(item.embed.toJSON().description).toBe("Sharpness V\nDurability: 9 / 10");
  });

  it("ignores broken shares", () => {
    expect(parseShares("x")).toEqual([]);
    expect(parseShares([null, { kind: "item" }, { kind: "boom", slots: [] }])).toEqual([]);
    expect(parseShares([{ kind: "ender", slots: [null, { id: 1 }] }])).toEqual([{ kind: "ender", slots: [null, null] }]);
  });
});

describe("downloading the game file", () => {
  const jar = Buffer.from("pretend this is 30 MB of Minecraft");
  const mojang = (sha1: string) =>
    vi.stubGlobal("fetch", async (url: string) => {
      if (url.includes("manifest")) return Response.json({ latest: { release: "1.0" }, versions: [{ id: "1.0", url: "https://mojang.test/1.0" }] });
      if (url.endsWith("/1.0")) return Response.json({ downloads: { client: { url: "https://mojang.test/client.jar", sha1 } } });
      return new Response(jar);
    });
  afterEach(() => vi.unstubAllGlobals());

  it("saves the file when the checksum matches", async () => {
    mojang(createHash("sha1").update(jar).digest("hex"));
    const file = await downloadGame(mkdtempSync(join(tmpdir(), "game-")), "1.0");
    expect(readFileSync(file)).toEqual(jar);
    expect(existsSync(`${file}.part`)).toBe(false);
  });

  it("keeps nothing when the download is damaged", async () => {
    mojang("0".repeat(40));
    const dir = mkdtempSync(join(tmpdir(), "game-"));
    await expect(downloadGame(dir, "1.0")).rejects.toThrow("damaged");
    expect(existsSync(join(dir, "minecraft", "1.0.jar"))).toBe(false);
    expect(existsSync(join(dir, "minecraft", "1.0.jar.part"))).toBe(false);
  });
});
