/**
 * The server guide in #guide. It is built from the same file as the in-game /info and /guide
 * (infra/server/essentials/info.txt), so the two can never say different things.
 * Docker mounts that file at content/guide.txt (see docker-compose.yml).
 */
import { readFileSync } from "node:fs";
import {
  ActionRowBuilder, EmbedBuilder, MessageFlags, StringSelectMenuBuilder,
  type MessageCreateOptions, type StringSelectMenuInteraction,
} from "discord.js";
import { EMBED, SERVER_ADDRESS } from "../brand.js";
import type { Ctx } from "../context.js";

export interface GuideChapter { key: string; title: string; body: string }
export interface Guide { title: string; intro: string; chapters: GuideChapter[] }

/** Turns one EssentialsX line into Discord markdown: aqua (&b) text becomes bold, other colour codes go. */
export function lineToMarkdown(line: string): string {
  const parts = line.split(/(&#[0-9a-fA-F]{6}|&[0-9a-fk-or])/);
  let aqua = false;
  let out = "";
  for (const part of parts) {
    if (/^&#[0-9a-fA-F]{6}$/.test(part) || /^&[0-9a-f]$/.test(part)) { aqua = part === "&b"; continue; }
    if (part === "&r") { aqua = false; continue; }
    if (/^&[k-o]$/.test(part)) continue;
    if (!part) continue;
    const trimmed = part.trim();
    if (aqua && trimmed) {
      const lead = part.slice(0, part.indexOf(trimmed));
      const tail = part.slice(part.indexOf(trimmed) + trimmed.length);
      out += `${lead}**${trimmed}**${tail}`;
    } else {
      out += part;
    }
  }
  return out.replace(/\*\*\s*\*\*/g, " ").trimEnd();
}

const strip = (line: string) => line.replace(/&#[0-9a-fA-F]{6}|&[0-9a-fk-or]/g, "").trim();

/** Splits info.txt into pages. "#name" starts a page; other lines starting with # are comments. */
export function parseGuide(text: string): Guide {
  const intro: string[] = [];
  const chapters: { key: string; lines: string[] }[] = [];
  for (const raw of text.split(/\r?\n/)) {
    const chapter = /^#([\w-]+)\s*$/.exec(raw);
    if (chapter) { chapters.push({ key: chapter[1]!.toLowerCase(), lines: [] }); continue; }
    if (raw.startsWith("#")) continue;
    (chapters.at(-1)?.lines ?? intro).push(raw);
  }
  const titleOf = (lines: string[], fallback: string) => {
    const first = lines.findIndex((l) => l.trim());
    if (first === -1) return { title: fallback, rest: [] as string[] };
    return { title: strip(lines[first]!) || fallback, rest: lines.slice(first + 1) };
  };
  const head = titleOf(intro, "Veto SMP guide");
  return {
    title: head.title,
    // The intro lists "/info <page>" commands; in Discord the menu replaces them.
    intro: head.rest.filter((l) => !/\/info\s+\w/.test(l)).map(lineToMarkdown).join("\n").trim(),
    chapters: chapters.map((c) => {
      const t = titleOf(c.lines, c.key);
      return { key: c.key, title: t.title, body: t.rest.map(lineToMarkdown).join("\n").trim() || "—" };
    }),
  };
}

export function loadGuide(ctx: Ctx): Guide | null {
  try {
    return parseGuide(readFileSync(ctx.config.guideFile, "utf8"));
  } catch {
    return null;
  }
}

const EMOJI: Record<string, string> = {
  start: "🚀", claims: "🚩", money: "🪙", pvp: "⚔️", clans: "🛡", discord: "🔗", commands: "📖",
  vote: "🗳", ranks: "🎖", staff: "🛠", events: "🎉",
};

export function guidePanel(guide: Guide | null): MessageCreateOptions {
  if (!guide || guide.chapters.length === 0) {
    return { embeds: [new EmbedBuilder().setColor(EMBED).setTitle("📘 Server guide").setDescription("Type `/info` in game for the guide.")] };
  }
  const embed = new EmbedBuilder().setColor(EMBED).setTitle(`📘 ${guide.title}`).setDescription(
    `${guide.intro ? `${guide.intro}\n\n` : ""}Pick a page below. Only you see the answer.\n` +
      `In game the same guide is \`/guide\` (a book) or \`/info <page>\`.\n\nServer: \`${SERVER_ADDRESS}\``,
  );
  embed.addFields(guide.chapters.slice(0, 25).map((c) => ({ name: `${EMOJI[c.key] ?? "📄"} ${c.title}`, value: `\`/info ${c.key}\``, inline: true })));
  const menu = new StringSelectMenuBuilder().setCustomId("guide:page").setPlaceholder("Open a page…").addOptions(
    guide.chapters.slice(0, 25).map((c) => ({ label: c.title.slice(0, 100), value: c.key, emoji: EMOJI[c.key] ?? "📄" })),
  );
  return { embeds: [embed], components: [new ActionRowBuilder<StringSelectMenuBuilder>().addComponents(menu)] };
}

export function chapterEmbed(guide: Guide, key: string): EmbedBuilder | null {
  const c = guide.chapters.find((ch) => ch.key === key);
  if (!c) return null;
  return new EmbedBuilder().setColor(EMBED).setTitle(`${EMOJI[c.key] ?? "📄"} ${c.title}`).setDescription(c.body.slice(0, 4000))
    .setFooter({ text: `In game: /info ${c.key}` });
}

export async function handleGuideSelect(ctx: Ctx, interaction: StringSelectMenuInteraction): Promise<void> {
  const guide = loadGuide(ctx);
  const embed = guide && chapterEmbed(guide, interaction.values[0] ?? "");
  await interaction.reply({
    embeds: embed ? [embed] : [], content: embed ? undefined : "That page is gone. Type `/info` in game.",
    flags: MessageFlags.Ephemeral,
  });
}
