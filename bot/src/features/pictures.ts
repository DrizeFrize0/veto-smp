/** Turns what players show with [item], [inv] and [ender] into Discord cards with a picture. */
import { existsSync } from "node:fs";
import { AttachmentBuilder, EmbedBuilder } from "discord.js";
import { COLORS } from "../brand.js";
import type { Config } from "../config.js";
import { defuseMentions, escapeMarkdown } from "../format.js";
import { Assets, FolderSource, JarFile, downloadGame } from "../render/assets.js";
import { Bitmap } from "../render/bitmap.js";
import { Painter } from "../render/cards.js";
import type { Item } from "../render/icons.js";

export type Share = { kind: "item"; item: Item } | { kind: "inv" | "ender"; slots: (Item | null)[] };
export interface Card { embed: EmbedBuilder; files: AttachmentBuilder[] }

const RETRY_MS = 60 * 60_000;
let painter: Painter | null = null;

/** Gets Minecraft's pictures ready in the background. Until then (or without internet) cards are text only. */
export async function startPictures(config: Pick<Config, "dataDir" | "minecraftVersion" | "packDir">): Promise<void> {
  try {
    const jar = new JarFile(await downloadGame(config.dataDir, config.minecraftVersion));
    painter = new Painter(new Assets(existsSync(config.packDir) ? [new FolderSource(config.packDir), jar] : [jar]));
    console.log("Item pictures ready");
  } catch (error) {
    console.warn("No item pictures yet, showing items as text. Trying again in an hour:", (error as Error).message);
    setTimeout(() => void startPictures(config), RETRY_MS).unref();
  }
}

/** For tests. */
export function usePainter(next: Painter | null): void {
  painter = next;
}

const isItem = (value: unknown): value is Item => {
  const item = value as Item | null;
  return typeof item?.id === "string" && typeof item.name === "string" && typeof item.count === "number";
};

/** Checks what VetoCore sent. Anything that isn't a share is left out. */
export function parseShares(value: unknown): Share[] {
  if (!Array.isArray(value)) return [];
  return value.slice(0, 3).flatMap((raw: Record<string, unknown> | null): Share[] => {
    if (raw?.kind === "item" && isItem(raw.item)) return [{ kind: "item", item: raw.item }];
    if ((raw?.kind === "inv" || raw?.kind === "ender") && Array.isArray(raw.slots)) {
      return [{ kind: raw.kind, slots: raw.slots.slice(0, 54).map((slot) => (isItem(slot) ? slot : null)) }];
    }
    return [];
  });
}

export const plural = (item: Item) => (item.count > 1 ? `${item.name} x${item.count}` : item.name);

/** The words in chat: "[Diamond Sword]", "[Steve's Inventory]". */
export function shareLabel(share: Share, player: string): string {
  if (share.kind === "item") return `[${plural(share.item)}]`;
  return `[${player}'s ${share.kind === "inv" ? "Inventory" : "Ender Chest"}]`;
}

const safe = (text: string) => defuseMentions(escapeMarkdown(text));

function itemText(item: Item): string {
  return [
    ...(item.enchants ?? []).map((e) => safe(e.name)),
    ...(item.lore ?? []).map((line) => (line.trim() ? `*${safe(line)}*` : "")),
    item.damage && item.max ? `Durability: ${item.max - item.damage} / ${item.max}` : "",
  ].filter(Boolean).join("\n").slice(0, 2000);
}

function slotsText(slots: (Item | null)[]): string {
  const totals = new Map<string, number>();
  for (const slot of slots) if (slot) totals.set(slot.name, (totals.get(slot.name) ?? 0) + slot.count);
  return [...totals].map(([name, count]) => `${count}x ${safe(name)}`).join(", ").slice(0, 2000) || "Empty";
}

/** A picture of a head-to-toe player for the inventory screen. Not worth waiting long for. */
async function playerBody(url: string | undefined): Promise<Bitmap | null> {
  if (!url) return null;
  try {
    const res = await fetch(url, { signal: AbortSignal.timeout(3_000) });
    return res.ok ? Bitmap.fromPng(Buffer.from(await res.arrayBuffer())) : null;
  } catch {
    return null;
  }
}

/** The card for one share. `n` keeps file names apart when a message shows several things. */
export async function shareCard(share: Share, player: string, bodyUrl: string | undefined, n: number): Promise<Card> {
  const embed = new EmbedBuilder().setColor(COLORS.sky);
  const files: AttachmentBuilder[] = [];
  const attach = (name: string, picture: Bitmap, alt: string) => {
    files.push(new AttachmentBuilder(picture.toPng(), { name, description: alt.slice(0, 1000) }));
    return `attachment://${name}`;
  };
  if (share.kind === "item") {
    const { item } = share;
    if (item.color !== undefined && item.color !== 0xffffff) embed.setColor(item.color & 0xffffff);
    embed.setTitle(safe(plural(item)).slice(0, 256));
    try {
      if (!painter) throw new Error("not ready");
      const tooltip = painter.tooltip(item);
      const icon = attach(`item${n}.png`, painter.icon(item), item.name);
      const text = tooltip ? attach(`tooltip${n}.png`, tooltip, [item.name, ...(item.enchants ?? []).map((e) => e.name), ...(item.lore ?? [])].join(", ")) : null;
      embed.setThumbnail(icon).setImage(text);
    } catch (error) {
      if (painter) console.warn(`Could not draw ${item.id}:`, (error as Error).message);
      files.length = 0;
      embed.setDescription(itemText(item) || null);
    }
    return { embed, files };
  }
  const title = shareLabel(share, player).slice(1, -1);
  embed.setTitle(safe(title));
  try {
    if (!painter) throw new Error("not ready");
    const picture = share.kind === "inv" ? painter.inventory(share.slots, await playerBody(bodyUrl)) : painter.chest("Ender Chest", share.slots);
    embed.setImage(attach(`${share.kind}${n}.png`, picture, `${title}: ${slotsText(share.slots)}`));
  } catch (error) {
    if (painter) console.warn("Could not draw an inventory:", (error as Error).message);
    embed.setDescription(slotsText(share.slots));
  }
  return { embed, files };
}

/** A small icon for an advancement card, or null. */
export function itemIcon(id: unknown): AttachmentBuilder | null {
  if (!painter || typeof id !== "string") return null;
  try {
    return new AttachmentBuilder(painter.icon({ id, name: "", count: 1 }).toPng(), { name: "icon.png" });
  } catch {
    return null;
  }
}
