/**
 * The bot's fixed messages: verify, welcome, rules, how to join, link, roles, support.
 * /setup posts them once and edits them on every re-run, so they're never duplicated.
 */
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { ActionRowBuilder, ButtonBuilder, ButtonStyle, EmbedBuilder, type MessageCreateOptions } from "discord.js";
import { SERVER_ADDRESS, WEBSITE, brandEmbed } from "../brand.js";
import type { Ctx } from "../context.js";
import { channelOf } from "../context.js";
import type { ChannelKey } from "./layout.js";
import { panelButtons } from "../tickets.js";
import { verifyPanel } from "../features/verify.js";
import { guidePanel, loadGuide } from "../features/guide.js";
import { applyPanel } from "../features/applications.js";

type Panel = { key: string; channel: ChannelKey; build: (ctx: Ctx) => MessageCreateOptions };

const row = (...buttons: ButtonBuilder[]) => new ActionRowBuilder<ButtonBuilder>().addComponents(...buttons);

/** Splits rules.md into embed fields: one per "## " section. */
export function rulesToEmbed(markdown: string): EmbedBuilder {
  const embed = brandEmbed();
  const [intro, ...sections] = markdown.split(/^## /m);
  const title = intro?.match(/^# (.+)$/m)?.[1] ?? "Rules";
  embed.setTitle(`📜 ${title}`);
  const introText = intro?.replace(/^# .+$/m, "").trim();
  if (introText) embed.setDescription(introText.slice(0, 4000));
  for (const section of sections.slice(0, 25)) {
    const [heading, ...body] = section.split("\n");
    embed.addFields({ name: (heading ?? "").trim().slice(0, 256) || "—", value: body.join("\n").trim().slice(0, 1024) || "—" });
  }
  return embed;
}

export const PANELS: Panel[] = [
  { key: "verify", channel: "verify", build: () => verifyPanel() },
  {
    key: "welcome",
    channel: "welcome",
    build: (ctx) => ({
      embeds: [brandEmbed().setTitle("❄ Welcome to Veto SMP").setDescription(
        "A Java survival server where **the players vote on the rules**.\n\n" +
          `**1.** Read <#${ctx.store.channel("rules")}>\n` +
          `**2.** Join: <#${ctx.store.channel("howToJoin")}>, then learn the basics in <#${ctx.store.channel("guide")}>\n` +
          `**3.** Link your account in <#${ctx.store.channel("linkAccount")}> to chat from Discord and vote\n` +
          `**4.** Pick your pings in <#${ctx.store.channel("roles")}>\n\n` +
          `Need help? <#${ctx.store.channel("support")}>`,
      )],
      components: [row(new ButtonBuilder().setStyle(ButtonStyle.Link).setLabel("Website").setURL(WEBSITE))],
    }),
  },
  {
    key: "rules",
    channel: "rules",
    build: (ctx) => {
      let markdown: string;
      try {
        markdown = readFileSync(ctx.config.rulesFile, "utf8");
      } catch {
        markdown = `# Rules\nThe full rules are on the website: ${WEBSITE}`;
      }
      return { embeds: [rulesToEmbed(markdown)] };
    },
  },
  ...([
    ["rulesHelper", "helper"],
    ["rulesMod", "mod"],
    ["rulesAdmin", "admin"],
    ["rulesDev", "dev"],
  ] as const).map(([channel, file]): Panel => ({
    key: channel,
    channel,
    build: (ctx) => {
      let markdown: string;
      try {
        markdown = readFileSync(join(dirname(ctx.config.rulesFile), "staff-rules", `${file}.md`), "utf8");
      } catch {
        markdown = `# ${file} rules\nNot written yet. Ask the owner.`;
      }
      return { embeds: [rulesToEmbed(markdown)] };
    },
  })),
  { key: "guide", channel: "guide", build: (ctx) => guidePanel(loadGuide(ctx)) },
  {
    key: "howToJoin",
    channel: "howToJoin",
    build: () => ({
      embeds: [brandEmbed().setTitle("❓ How to join").addFields(
        { name: "Address", value: `\`${SERVER_ADDRESS}\`` },
        { name: "Version", value: "Java Edition, latest version. Older versions work too." },
        { name: "First time?", value: "Type `/register <password> <password>` when you join, then `/login <password>` next time." },
        { name: "Voice chat", value: "Install the Simple Voice Chat mod to talk in game. Optional." },
        { name: "First hour", value: "Claim land with the golden shovel from your starter kit. Invited by a friend? Type `/invitedby <their name>` now: you both get paid after 2 hours." },
        { name: "Money", value: "`/sell hand` for crops and mob drops, chest shops for everything else, and `/vote` once a day for $250 + 100 claim blocks." },
      )],
    }),
  },
  {
    key: "linkAccount",
    channel: "linkAccount",
    build: () => ({
      embeds: [brandEmbed().setTitle("🔗 Link your Minecraft account").setDescription(
        "**Why?** $250 in game the first time you link, talk in the game chat from Discord, vote for mayor and sign petitions here, see your /stats, and get your Founder role.\n\n" +
          "**How:**\n1. Join the server and type `/link` in game. You get a 6-digit code.\n2. Press **Link account** below and paste the code.",
      )],
      components: [row(
        new ButtonBuilder().setCustomId("link:open").setStyle(ButtonStyle.Primary).setLabel("Link account").setEmoji("🔗"),
        new ButtonBuilder().setCustomId("link:unlink").setStyle(ButtonStyle.Secondary).setLabel("Unlink"),
      )],
    }),
  },
  {
    key: "roles",
    channel: "roles",
    build: () => ({
      embeds: [brandEmbed().setTitle("🎭 Pick your pings").setDescription(
        "Press a button to turn a ping on. Press again to turn it off.",
      )],
      components: [row(
        new ButtonBuilder().setCustomId("role:pingEvents").setStyle(ButtonStyle.Secondary).setLabel("Events").setEmoji("🎉"),
        new ButtonBuilder().setCustomId("role:pingVote").setStyle(ButtonStyle.Secondary).setLabel("Town Hall").setEmoji("🏛"),
        new ButtonBuilder().setCustomId("role:pingDevlog").setStyle(ButtonStyle.Secondary).setLabel("Dev-log").setEmoji("🛠"),
      )],
    }),
  },
  {
    key: "support",
    channel: "support",
    build: () => ({
      embeds: [brandEmbed().setTitle("🎫 Need help?").setDescription(
        "**Get help**: questions, lost items, anything else.\n" +
          "**Report a player**: griefing, cheating, harassment.\n" +
          "**Report a bug**: something broken in game or in Discord.\n" +
          "**Appeal**: think a ban, mute or warning was wrong? Tell us why.\n\n" +
          "A private channel opens that only you and staff can see.",
      )],
      components: [panelButtons()],
    }),
  },
  { key: "apply", channel: "apply", build: (ctx) => applyPanel(ctx.store.get().applications.open) },
  {
    key: "suggestions",
    channel: "suggestions",
    build: () => ({
      embeds: [brandEmbed().setTitle("💡 Suggestions").setDescription(
        "Post **one idea per message**. Everyone votes with 👍 👎 and you can discuss it in the thread the bot opens.\nIdeas for a new **law** go in 🏛・town-hall (💡 Suggest a rule) or in game with `/laws suggest`: the most-voted one becomes a weekly law.",
      )],
    }),
  },
];

/** Posts a message once and edits it afterwards. Remembers the message ID under `key`. */
export async function upsertMessage(ctx: Ctx, key: string, channelKey: ChannelKey, payload: MessageCreateOptions): Promise<string | null> {
  const channel = await channelOf(ctx, channelKey);
  if (!channel || !("messages" in channel)) return null;
  const savedId = ctx.store.get().messages[key];
  if (savedId) {
    const existing = await channel.messages.fetch(savedId).catch(() => null);
    if (existing) {
      await existing.edit({ content: payload.content ?? null, embeds: payload.embeds ?? [], components: payload.components ?? [] });
      return existing.id;
    }
  }
  const sent = await channel.send({ ...payload, allowedMentions: { parse: [] } });
  ctx.store.update((s) => { s.messages[key] = sent.id; });
  return sent.id;
}

export async function publishPanels(ctx: Ctx): Promise<void> {
  for (const panel of PANELS) {
    await upsertMessage(ctx, panel.key, panel.channel, panel.build(ctx));
  }
}
