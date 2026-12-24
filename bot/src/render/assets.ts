/**
 * Minecraft's own textures and models, for drawing items like the game does.
 * They belong to Mojang, so they're not in this repo: the bot downloads the official game file once
 * (about 30 MB, checked against Mojang's checksum) into its data folder and reads pictures straight out of it.
 */
import { createHash } from "node:crypto";
import { closeSync, existsSync, fstatSync, mkdirSync, openSync, readFileSync, readSync, readdirSync, renameSync, rmSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { inflateRawSync } from "node:zlib";
import { Bitmap } from "./bitmap.js";

const MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
const WANTED = /^assets\/minecraft\/(items\/|models\/|font\/|textures\/(item|block|entity|font|gui\/container)\/)/;

/** Something that can hand out files like "assets/minecraft/items/stone.json". */
export interface FileSource {
  read(path: string): Buffer | null;
}

/** Reads files out of a jar (a zip) without unpacking it. */
export class JarFile implements FileSource {
  private readonly fd: number;
  private readonly entries = new Map<string, { offset: number; size: number; packed: boolean }>();

  constructor(file: string) {
    this.fd = openSync(file, "r");
    try {
      const length = fstatSync(this.fd).size;
      const tail = this.bytes(Math.max(0, length - 65_557), Math.min(length, 65_557));
      const end = tail.lastIndexOf(Buffer.from([0x50, 0x4b, 5, 6]));
      if (end < 0) throw new Error("not a jar file");
      const list = this.bytes(tail.readUInt32LE(end + 16), tail.readUInt32LE(end + 12));
      for (let at = 0; at + 46 <= list.length && list.readUInt32LE(at) === 0x02014b50;) {
        const nameLength = list.readUInt16LE(at + 28);
        const name = list.toString("utf8", at + 46, at + 46 + nameLength);
        if (WANTED.test(name)) {
          this.entries.set(name, { offset: list.readUInt32LE(at + 42), size: list.readUInt32LE(at + 20), packed: list.readUInt16LE(at + 10) !== 0 });
        }
        at += 46 + nameLength + list.readUInt16LE(at + 30) + list.readUInt16LE(at + 32);
      }
    } catch (error) {
      this.close();
      throw error;
    }
  }

  private bytes(offset: number, size: number): Buffer {
    const buffer = Buffer.alloc(size);
    readSync(this.fd, buffer, 0, size, offset);
    return buffer;
  }

  read(path: string): Buffer | null {
    const entry = this.entries.get(path);
    if (!entry) return null;
    const head = this.bytes(entry.offset, 30);
    const data = this.bytes(entry.offset + 30 + head.readUInt16LE(26) + head.readUInt16LE(28), entry.size);
    return entry.packed ? inflateRawSync(data) : data;
  }

  close(): void {
    closeSync(this.fd);
  }
}

/** Our own resource pack, unpacked in a folder. */
export class FolderSource implements FileSource {
  constructor(private readonly root: string) {}
  read(path: string): Buffer | null {
    const file = join(this.root, path);
    return !path.includes("..") && existsSync(file) ? readFileSync(file) : null;
  }
}

/** Looks in each source in order, and remembers what it read. */
export class Assets {
  private readonly pictures = new Map<string, Bitmap | null>();
  constructor(private readonly sources: FileSource[]) {}

  json(id: string, folder: string): Record<string, unknown> | null {
    const file = this.find(id, folder, ".json");
    return file ? (JSON.parse(file.toString("utf8")) as Record<string, unknown>) : null;
  }

  /** A texture by its ID, like "minecraft:item/stick". */
  texture(id: string): Bitmap | null {
    const known = this.pictures.get(id);
    if (known !== undefined) return known;
    const file = this.find(id, "textures", ".png");
    const picture = file ? Bitmap.fromPng(file) : null;
    if (this.pictures.size > 600) this.pictures.clear();
    this.pictures.set(id, picture);
    return picture;
  }

  private find(id: string, folder: string, ending: string): Buffer | null {
    const [space, path] = id.includes(":") ? (id.split(":", 2) as [string, string]) : ["minecraft", id];
    for (const source of this.sources) {
      const file = source.read(`assets/${space}/${folder}/${path}${ending}`);
      if (file) return file;
    }
    return null;
  }
}

async function get(url: string): Promise<Response> {
  const res = await fetch(url, { signal: AbortSignal.timeout(180_000) });
  if (!res.ok) throw new Error(`${new URL(url).host} answered ${res.status}`);
  return res;
}

/** The game file for this version: the saved one, or a fresh download. Old versions are deleted. */
export async function downloadGame(dataDir: string, version: string): Promise<string> {
  const dir = join(dataDir, "minecraft");
  const file = join(dir, `${version}.jar`);
  if (existsSync(file)) return file;
  const manifest = (await (await get(MANIFEST)).json()) as { latest: { release: string }; versions: { id: string; url: string }[] };
  const entry = manifest.versions.find((v) => v.id === version) ?? manifest.versions.find((v) => v.id === manifest.latest.release);
  if (!entry) throw new Error(`Minecraft ${version} not found`);
  const info = (await (await get(entry.url)).json()) as { downloads: { client: { url: string; sha1: string } } };
  const jar = await get(info.downloads.client.url);
  mkdirSync(dir, { recursive: true });
  for (const old of readdirSync(dir)) if (/^[\w.-]+\.jar(\.part)?$/.test(old)) rmSync(join(dir, old));
  // Straight to disk in small pieces: holding the whole file in memory pushed the bot over its limit.
  const hash = createHash("sha1");
  const out = openSync(`${file}.part`, "w");
  try {
    for await (const piece of jar.body ?? []) {
      hash.update(piece);
      writeFileSync(out, piece);
    }
  } finally {
    closeSync(out);
  }
  if (hash.digest("hex") !== info.downloads.client.sha1) {
    rmSync(`${file}.part`);
    throw new Error("the download was damaged");
  }
  renameSync(`${file}.part`, file);
  return file;
}
