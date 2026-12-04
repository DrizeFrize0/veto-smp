/**
 * Vulcan anti-cheat alerts and punishments, sent by VetoCore (/vetoac), shown as branded embeds in #anticheat.
 * Pure builder functions so they're tested without Discord.
 */
import { EmbedBuilder } from "discord.js";
import { COLORS, SERVER_ADDRESS } from "../brand.js";

export interface AntiCheatData {
  name: string;
  check: string;
  type: string;
  vl: number;
  maxVl: number;
  folded: number;
  ping?: number;
  client?: string;
  tps?: number;
  uuid?: string;
  action?: string;
}

/** Escapes only what changes how an embed title looks; check names and Minecraft names are plain already. */
function escapeMarkdown(text: string): string {
  return text.replace(/([\\*_`~|])/g, "\\$1");
}

function str(value: unknown, max = 60): string {
  return typeof value === "string" ? value.slice(0, max) : "";
}
function num(value: unknown): number {
  const n = Number(value);
  return Number.isFinite(n) ? n : 0;
}

export function parseAntiCheat(data: Record<string, unknown>): AntiCheatData | null {
  const name = str(data.name, 16);
  if (!/^[A-Za-z0-9_]{1,16}$/.test(name)) return null;
  return {
    name,
    check: str(data.check) || "Unknown",
    type: str(data.type, 10),
    vl: num(data.vl),
    maxVl: num(data.maxVl),
    folded: num(data.folded),
    ping: data.ping === undefined ? undefined : num(data.ping),
    client: str(data.client, 40) || undefined,
    tps: data.tps === undefined ? undefined : num(data.tps),
    uuid: /^[0-9a-f-]{36}$/i.test(str(data.uuid, 36)) ? str(data.uuid, 36) : undefined,
    action: str(data.action, 200) || undefined,
  };
}

/** How sure Vulcan is, from VL / max VL: low = sky blue, medium = gold, high = red. */
export function severity(vl: number, maxVl: number): { label: string; color: number; bar: string } {
  const ratio = maxVl > 0 ? Math.min(1, vl / maxVl) : 0;
  const filled = Math.round(ratio * 10);
  const bar = "▰".repeat(filled) + "▱".repeat(10 - filled);
  if (ratio >= 0.75) return { label: "High", color: COLORS.red, bar };
  if (ratio >= 0.4) return { label: "Medium", color: COLORS.gold, bar };
  return { label: "Low", color: COLORS.sky, bar };
}

function head(uuid: string | undefined, name: string): string {
  return `https://mc-heads.net/avatar/${uuid ?? name}/64`;
}

function details(d: AntiCheatData): { name: string; value: string; inline: boolean }[] {
  const fields = [];
  if (d.ping !== undefined) fields.push({ name: "📶 Ping", value: `${d.ping} ms`, inline: true });
  if (d.tps !== undefined) fields.push({ name: "⏱ TPS", value: `${d.tps}`, inline: true });
  if (d.client) fields.push({ name: "🧩 Client", value: escapeMarkdown(d.client), inline: true });
  return fields;
}

export function alertEmbed(d: AntiCheatData): EmbedBuilder {
  const sev = severity(d.vl, d.maxVl);
  const check = escapeMarkdown(`${d.check}${d.type ? ` (${d.type})` : ""}`);
  const lag = (d.ping ?? 0) > 250 || (d.tps ?? 20) < 18;
  return new EmbedBuilder()
    .setColor(sev.color)
    .setAuthor({ name: "Veto Shield · Alert", iconURL: head(d.uuid, d.name) })
    .setTitle(`${escapeMarkdown(d.name)} flagged ${check}`)
    .setDescription(
      [
        `**Confidence** ${sev.label}  \`${sev.bar}\`  **${d.vl}**/${d.maxVl || "?"} VL`,
        d.folded > 0 ? `↻ +${d.folded} more flag${d.folded === 1 ? "" : "s"} for this check in the last minute` : "",
        lag ? "⚠️ High ping or low TPS: could be lag, watch before acting." : "",
      ].filter(Boolean).join("\n"),
    )
    .addFields(details(d))
    .setThumbnail(`https://mc-heads.net/body/${d.uuid ?? d.name}/100`)
    .setFooter({ text: `Spectate in vanish before acting · ${SERVER_ADDRESS}` })
    .setTimestamp(new Date());
}

export function punishEmbed(d: AntiCheatData): EmbedBuilder {
  const check = escapeMarkdown(`${d.check}${d.type ? ` (${d.type})` : ""}`);
  return new EmbedBuilder()
    .setColor(COLORS.red)
    .setAuthor({ name: "Veto Shield · Punishment", iconURL: head(d.uuid, d.name) })
    .setTitle(d.action ? `🔨 ${escapeMarkdown(d.name)} was removed for ${check}` : `🚩 ${escapeMarkdown(d.name)} hit the limit on ${check}`)
    .setDescription(
      [`Reached **${d.vl}** VL on ${check}.`, d.action
        ? `Ran: \`${d.action.replace(/`/g, "'")}\``
        : "**Alert-only mode**: nobody was banned. Check it, then `/mc tempban` if it's real."].join("\n"),
    )
    .addFields(details(d))
    .setThumbnail(`https://mc-heads.net/body/${d.uuid ?? d.name}/100`)
    .setFooter({ text: "Wrong? Reverse with /mc unban and note it in the ticket." })
    .setTimestamp(new Date());
}
