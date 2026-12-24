/** Draws an item the way it looks in an inventory slot: flat pictures, blocks in 3D, dyes and potion colours. */
import type { Assets } from "./assets.js";
import { Bitmap, rgb } from "./bitmap.js";

/** An item as VetoCore describes it (core/…/share/ItemJson.java). */
export interface Item {
  id: string;
  name: string;
  count: number;
  damage?: number;
  max?: number;
  glint?: boolean;
  model?: string;
  tint?: number;
  color?: number;
  enchants?: { name: string; curse?: boolean }[];
  lore?: string[];
}

type Json = Record<string, unknown>;
type Vec = [number, number, number];
type Side = "north" | "south" | "west" | "east" | "up" | "down";
interface Face { uv?: number[]; texture: string; rotation?: number; tintindex?: number }
interface Box { from: Vec; to: Vec; faces: Partial<Record<Side, Face>>; rotation?: { origin?: Vec; axis?: string; angle?: number }; shade?: boolean }
interface Model { flat: boolean; textures: Record<string, string>; boxes: Box[]; rotation: Vec; move: Vec; scale: Vec; shaded: boolean; posed: boolean }

const GRASS = 0x7cbd6b;
const LEATHER = 0xa06540;
const bare = (id: unknown) => String(id ?? "").replace(/^minecraft:/, "");
const isObject = (value: unknown): value is Json => typeof value === "object" && value !== null && !Array.isArray(value);
const vec = (value: unknown, or: Vec): Vec => (Array.isArray(value) && value.length === 3 ? (value.map(Number) as Vec) : or);

/** The item's icon, `size` pixels wide and high. Null if there's nothing to draw it with. */
export function drawIcon(assets: Assets, item: Item, size: number): Bitmap | null {
  const definition = assets.json(item.model ?? item.id, "items") ?? assets.json(item.id, "items");
  if (!isObject(definition?.model)) return null;
  const icon = new Bitmap(size, size);
  const drawn = drawNode(assets, definition.model, item, icon, 0);
  if (!drawn) return null;
  if (item.glint) shine(icon);
  return icon;
}

/** Item files are a small tree: "if broken use this model, else that one". Walks it for an item just lying in a slot. */
function drawNode(assets: Assets, node: Json, item: Item, icon: Bitmap, depth: number): boolean {
  if (depth > 8) return false;
  const go = (next: unknown) => isObject(next) && drawNode(assets, next, item, icon, depth + 1);
  switch (bare(node.type)) {
    case "model": {
      const model = loadModel(assets, String(node.model));
      return !!model && drawModel(assets, model, tints(node.tints, item), icon);
    }
    case "condition":
      return go(node.on_false);
    case "select": {
      const cases = Array.isArray(node.cases) ? node.cases.filter(isObject) : [];
      const inSlot = bare(node.property) === "display_context" ? cases.find((c) => [c.when].flat().includes("gui")) : undefined;
      return go(inSlot?.model ?? node.fallback ?? cases[0]?.model);
    }
    case "range_dispatch": {
      const entries = Array.isArray(node.entries) ? node.entries.filter(isObject) : [];
      return go(node.fallback ?? entries[0]?.model);
    }
    case "composite":
      return Array.isArray(node.models) && node.models.map(go).some(Boolean);
    case "special": {
      const base = loadModel(assets, String(node.base));
      const special = isObject(node.model) ? specialModel(assets, node.model, base) : null;
      if (special) return drawModel(assets, special, [], icon);
      const picture = base?.textures.particle; // shields, banners…: at least the right material
      return !!picture && drawModel(assets, { ...base!, flat: true, textures: { layer0: picture } }, [], icon);
    }
    default:
      return false;
  }
}

function tints(list: unknown, item: Item): (number | undefined)[] {
  if (!Array.isArray(list)) return [];
  return list.filter(isObject).map((t) => {
    const own = typeof t.default === "number" ? t.default : typeof t.value === "number" ? t.value : undefined;
    switch (bare(t.type)) {
      case "grass": return GRASS;
      case "dye": return item.tint ?? own ?? LEATHER;
      case "potion": return item.tint ?? own;
      default: return own;
    }
  }).map((c) => (c === undefined ? undefined : c & 0xffffff));
}

/** Follows a model's parents and puts their settings together. The child wins. */
function loadModel(assets: Assets, id: string): Model | null {
  const chain: Json[] = [];
  let flat = false;
  for (let next: string | undefined = id; next && chain.length < 12;) {
    const name = bare(next);
    if (name === "item/generated" || name === "builtin/generated") flat = true;
    const json = assets.json(next, "models");
    if (!json) {
      if (!chain.length) return null;
      break;
    }
    chain.push(json);
    next = typeof json.parent === "string" ? json.parent : undefined;
  }
  const textures: Record<string, string> = {};
  for (const json of [...chain].reverse()) {
    if (!isObject(json.textures)) continue;
    for (const [key, value] of Object.entries(json.textures)) {
      textures[key] = isObject(value) ? String(value.sprite) : String(value);
    }
  }
  const gui = chain.map((j) => (isObject(j.display) ? j.display.gui : undefined)).find(isObject);
  const boxes = chain.find((j) => Array.isArray(j.elements))?.elements as Box[] | undefined;
  return {
    flat: flat && !boxes, textures, boxes: boxes ?? [],
    rotation: vec(gui?.rotation, [0, 0, 0]), move: vec(gui?.translation, [0, 0, 0]), scale: vec(gui?.scale, [1, 1, 1]),
    posed: !!gui,
    shaded: chain.map((j) => j.gui_light).find((l) => l !== undefined) !== "front",
  };
}

/** How blocks are turned in a slot, when the model file doesn't say. */
const POSE = { rotation: [30, 45, 0] as Vec, move: [0, 0, 0] as Vec, scale: [0.625, 0.625, 0.625] as Vec };

/** Chests, shulker boxes and heads have no model file, so their shapes are here. */
function specialModel(assets: Assets, spec: Json, base: Model | null): Model | null {
  const type = bare(spec.type);
  const name = bare(spec.texture);
  const model = (texture: string, boxes: Box[]): Model | null =>
    assets.texture(texture) ? {
      flat: false, textures: { all: texture }, boxes,
      ...(base?.posed ? { rotation: base.rotation, move: base.move, scale: base.scale } : POSE), shaded: true, posed: true,
    } : null;
  if (type === "chest") {
    return model(`entity/chest/${name || "normal"}`, [
      skinBox([1, 0, 1], [15, 10, 15], 0, 19, 64, 64, true),
      skinBox([1, 9, 1], [15, 14, 15], 0, 0, 64, 64, true),
      skinBox([7, 7, 15], [9, 11, 16], 0, 0, 64, 64, true),
    ]);
  }
  if (type === "shulker_box") {
    return model(`entity/shulker/${name || "shulker"}`, [
      skinBox([0, 0, 0], [16, 8, 16], 0, 28, 64, 64), skinBox([0, 4, 0], [16, 16, 16], 0, 0, 64, 64),
    ]);
  }
  if (type === "head" || type === "player_head") {
    const texture = ({
      skeleton: "entity/skeleton/skeleton", wither_skeleton: "entity/skeleton/wither_skeleton", zombie: "entity/zombie/zombie",
      creeper: "entity/creeper/creeper", player: "entity/player/wide/steve",
    } as Record<string, string>)[type === "player_head" ? "player" : bare(spec.kind)];
    const size = texture ? assets.texture(texture) : null;
    return size ? model(texture!, [skinBox([4, 0, 4], [12, 8, 12], 0, 0, size.width, size.height)]) : null;
  }
  return null;
}

/** A box painted from a skin-style texture: top and bottom side by side, the four walls under them. */
function skinBox(from: Vec, to: Vec, u: number, v: number, width: number, height: number, flipped = false): Box {
  const [w, h, d] = [to[0] - from[0], to[1] - from[1], to[2] - from[2]];
  const face = (x: number, y: number, fw: number, fh: number): Face => {
    const [u0, u1] = [(x / width) * 16, ((x + fw) / width) * 16];
    const [v0, v1] = [(y / height) * 16, ((y + fh) / height) * 16];
    return { texture: "#all", uv: flipped ? [u0, v1, u1, v0] : [u0, v0, u1, v1] };
  };
  const [first, second] = [face(u + d, v, w, d), face(u + d + w, v, w, d)];
  return {
    from, to, faces: {
      up: flipped ? second : first, down: flipped ? first : second,
      west: face(u, v + d, d, h), north: face(u + d, v + d, w, h), east: face(u + d + w, v + d, d, h), south: face(u + d + w + d, v + d, w, h),
    },
  };
}

function drawModel(assets: Assets, model: Model, colors: (number | undefined)[], icon: Bitmap): boolean {
  const texture = (ref: string | undefined): Bitmap | null => {
    let name = ref;
    for (let i = 0; name?.startsWith("#") && i < 8; i++) name = model.textures[name.slice(1)];
    return name && !name.startsWith("#") ? assets.texture(name) : null;
  };
  if (model.flat) {
    let drawn = false;
    for (let layer = 0; layer < 5; layer++) {
      const picture = texture(model.textures[`layer${layer}`]);
      if (!picture) continue;
      drawn = true;
      paintFlat(picture, colors[layer], icon);
    }
    return drawn;
  }
  if (!model.boxes.length) return false;
  // Drawn twice as big, then shrunk, so slanted edges come out smooth.
  const big = new Bitmap(icon.width * 2, icon.height * 2);
  const depth = new Float32Array(big.width * big.height).fill(-Infinity);
  let drawn = false;
  for (const box of model.boxes) {
    for (const [side, face] of Object.entries(box.faces) as [Side, Face][]) {
      const picture = texture(face.texture);
      if (!picture) continue;
      drawn = true;
      const color = face.tintindex === undefined || face.tintindex < 0 ? undefined : colors[face.tintindex];
      paintFace(model, box, side, face, picture, color, big, depth);
    }
  }
  if (drawn) icon.draw(big.resize(icon.width, icon.height), 0, 0);
  return drawn;
}

function paintFlat(picture: Bitmap, color: number | undefined, icon: Bitmap): void {
  const side = Math.min(picture.width, picture.height); // animated pictures: first frame
  const [r, g, b] = rgb(color ?? 0xffffff);
  for (let y = 0; y < icon.height; y++) {
    for (let x = 0; x < icon.width; x++) {
      const i = (Math.floor((y * side) / icon.height) * picture.width + Math.floor((x * side) / icon.width)) * 4;
      const p = picture.data;
      icon.blend(x, y, (p[i]! * r) / 255, (p[i + 1]! * g) / 255, (p[i + 2]! * b) / 255, p[i + 3]!);
    }
  }
}

const LIGHT: Record<Side, number> = { up: 1, down: 0.5, north: 0.8, south: 0.8, west: 0.6, east: 0.6 };

/** Three corners of a side as seen from outside (top left, top right, bottom left) and its default texture area. */
function sideOf([x1, y1, z1]: Vec, [x2, y2, z2]: Vec, side: Side): { corners: [Vec, Vec, Vec]; uv: number[] } {
  switch (side) {
    case "north": return { corners: [[x2, y2, z1], [x1, y2, z1], [x2, y1, z1]], uv: [16 - x2, 16 - y2, 16 - x1, 16 - y1] };
    case "south": return { corners: [[x1, y2, z2], [x2, y2, z2], [x1, y1, z2]], uv: [x1, 16 - y2, x2, 16 - y1] };
    case "west": return { corners: [[x1, y2, z1], [x1, y2, z2], [x1, y1, z1]], uv: [z1, 16 - y2, z2, 16 - y1] };
    case "east": return { corners: [[x2, y2, z2], [x2, y2, z1], [x2, y1, z2]], uv: [16 - z2, 16 - y2, 16 - z1, 16 - y1] };
    case "up": return { corners: [[x1, y2, z1], [x2, y2, z1], [x1, y2, z2]], uv: [x1, z1, x2, z2] };
    case "down": return { corners: [[x1, y1, z2], [x2, y1, z2], [x1, y1, z1]], uv: [x1, 16 - z2, x2, 16 - z1] };
  }
}

function turn([x, y, z]: Vec, axis: string, degrees: number): Vec {
  const a = (degrees * Math.PI) / 180;
  const [c, s] = [Math.cos(a), Math.sin(a)];
  if (axis === "x") return [x, y * c - z * s, y * s + z * c];
  if (axis === "y") return [x * c + z * s, y, -x * s + z * c];
  return [x * c - y * s, x * s + y * c, z];
}

function paintFace(model: Model, box: Box, side: Side, face: Face, picture: Bitmap, color: number | undefined, out: Bitmap, depth: Float32Array): void {
  const { corners, uv: own } = sideOf(box.from, box.to, side);
  const toScreen = (corner: Vec): Vec => {
    let p = corner;
    const r = box.rotation;
    if (r?.axis && r.angle) {
      const o = r.origin ?? [8, 8, 8];
      const t = turn([p[0] - o[0], p[1] - o[1], p[2] - o[2]], r.axis, r.angle);
      p = [t[0] + o[0], t[1] + o[1], t[2] + o[2]];
    }
    p = [(p[0] - 8) * model.scale[0], (p[1] - 8) * model.scale[1], (p[2] - 8) * model.scale[2]];
    p = turn(turn(turn(p, "z", model.rotation[2]), "y", model.rotation[1]), "x", model.rotation[0]);
    return [((p[0] + model.move[0] + 8) / 16) * out.width, ((8 - p[1] - model.move[1]) / 16) * out.height, p[2]];
  };
  const [tl, tr, bl] = corners.map(toScreen) as [Vec, Vec, Vec];
  const [ax, ay, bx, by] = [tr[0] - tl[0], tr[1] - tl[1], bl[0] - tl[0], bl[1] - tl[1]];
  const area = ax * by - ay * bx;
  if (area <= 1e-6) return; // facing away from us, or edge-on

  const [u0, v0, u1, v1] = (face.uv ?? own) as [number, number, number, number];
  // Texture corners in the game's order (top left, bottom left, bottom right, top right), shifted by the face's rotation.
  const uvs = [[u0, v0], [u0, v1], [u1, v1], [u1, v0]] as const;
  const shift = ((face.rotation ?? 0) / 90) % 4;
  const [uvTl, uvBl, uvTr] = [uvs[shift % 4]!, uvs[(shift + 1) % 4]!, uvs[(shift + 3) % 4]!];
  const frame = Math.min(picture.width, picture.height); // animated blocks: first frame
  const tall = picture.height % picture.width === 0 ? frame : picture.height;

  const light = model.shaded && box.shade !== false ? LIGHT[side] : 1;
  const [r, g, b] = rgb(color ?? 0xffffff).map((c) => (c / 255) * light) as Vec;
  const xs = [tl[0], tr[0], bl[0], tr[0] + bx];
  const ys = [tl[1], tr[1], bl[1], tr[1] + by];
  for (let y = Math.max(0, Math.floor(Math.min(...ys))); y < Math.min(out.height, Math.ceil(Math.max(...ys))); y++) {
    for (let x = Math.max(0, Math.floor(Math.min(...xs))); x < Math.min(out.width, Math.ceil(Math.max(...xs))); x++) {
      const [dx, dy] = [x + 0.5 - tl[0], y + 0.5 - tl[1]];
      const s = (dx * by - dy * bx) / area;
      const t = (dy * ax - dx * ay) / area;
      if (s < 0 || s >= 1 || t < 0 || t >= 1) continue;
      const near = tl[2] + s * (tr[2] - tl[2]) + t * (bl[2] - tl[2]);
      const at = y * out.width + x;
      if (near <= depth[at]!) continue;
      const u = uvTl[0] + s * (uvTr[0] - uvTl[0]) + t * (uvBl[0] - uvTl[0]);
      const v = uvTl[1] + s * (uvTr[1] - uvTl[1]) + t * (uvBl[1] - uvTl[1]);
      const px = Math.min(picture.width - 1, Math.max(0, Math.floor((u / 16) * picture.width)));
      const py = Math.min(tall - 1, Math.max(0, Math.floor((v / 16) * tall)));
      const i = (py * picture.width + px) * 4;
      const alpha = picture.data[i + 3]!;
      if (alpha < 26) continue;
      out.blend(x, y, picture.data[i]! * r, picture.data[i + 1]! * g, picture.data[i + 2]! * b, alpha);
      depth[at] = near;
    }
  }
}

/** The purple shine of enchanted items, as two still diagonal bands. */
function shine(icon: Bitmap): void {
  for (let y = 0; y < icon.height; y++) {
    for (let x = 0; x < icon.width; x++) {
      if (icon.data[(y * icon.width + x) * 4 + 3]! < 26) continue;
      const band = Math.sin(((x + y * 0.6) / icon.width) * Math.PI * 3);
      icon.blend(x, y, 150, 80, 230, 45 + Math.max(0, band) * 60);
    }
  }
}
