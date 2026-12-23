/**
 * The bot's fixed messages: verify, welcome, rules, how to join, link, roles, support.
 * /setup posts them once and edits them on every re-run, so they're never duplicated.
 */
import { createHash } from "node:crypto";
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { ActionRowBuilder, ButtonBuilder, ButtonStyle, DiscordAPIError, EmbedBuilder, RESTJSONErrorCodes, type MessageCreateOptions } from "discord.js";
import { COLORS, SERVER_ADDRESS, WEBSITE, brandEmbed, withBanner, type Banner } from "../brand.js";
import type { Ctx } from "../context.js";
import { channelOf } from "../context.js";
import { explain, inParallel } from "./apply.js";
import type { ChannelKey } from "./layout.js";
import { panelButtons } from "../tickets.js";
import { verifyPanel } from "../features/verify.js";
import { guidePanel, loadGuide } from "../features/guide.js";
import { aboutPanel } from "../features/about.js";
import { applyPanel } from "../features/applications.js";

interface Panel {
  key: string;
  channel: ChannelKey;
  /** Header picture and edge colour. Staff panels go without. */
  theme?: [Banner, number];
  build: (ctx: Ctx) => MessageCreateOptions;
}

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
  { key: "verify", channel: "verify", theme: ["verify", COLORS.green], build: () => verifyPanel() },
  {
    key: "welcome",
    channel: "welcome",
    theme: ["welcome", COLORS.sky],
    build: (ctx) => ({
      embeds: [brandEmbed().setTitle("❄ Welcome to Veto SMP").setDescription(
        "**Minecraft survival where the players vote on the rules, and the mayor can veto them.**\n\n" +
          "Every week a new law changes the game, like double ore or no sleeping. Every month you elect a mayor who gets 2 vetoes. Bad mayor? Vote them out.\n\n" +
          `**1.** Read <#${ctx.store.channel("rules")}>\n` +
          `**2.** Join: <#${ctx.store.channel("howToJoin")}>, then learn the basics in <#${ctx.store.channel("guide")}>\n` +
          `**3.** Link your account in <#${ctx.store.channel("linkAccount")}> to chat from Discord and vote for mayor in <#${ctx.store.channel("vetoVote")}>\n` +
          `**4.** Pick your pings in <#${ctx.store.channel("roles")}>\n\n` +
          `Need help? <#${ctx.store.channel("support")}>`,
      )],
      components: [row(new ButtonBuilder().setStyle(ButtonStyle.Link).setLabel("Website").setURL(WEBSITE))],
    }),
  },
  { key: "about", channel: "about", theme: ["about-us", COLORS.sky], build: aboutPanel },
  {
    key: "rules",
    channel: "rules",
    theme: ["rules", COLORS.sky],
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
  { key: "guide", channel: "guide", theme: ["guide", COLORS.sky], build: (ctx) => guidePanel(loadGuide(ctx)) },
  {
    key: "howToJoin",
    channel: "howToJoin",
    theme: ["how-to-join", COLORS.sky],
    build: () => ({
      embeds: [brandEmbed().setTitle("❓ How to join").addFields(
        { name: "Address", value: `\`${SERVER_ADDRESS}\`` },
        { name: "Version", value: "Java Edition, latest version. Older versions work too." },
        { name: "First time?", value: "Type `/register <password> <password>` when you join, then `/login <password>` next time." },
        { name: "Voice chat", value: "Install the Simple Voice Chat mod to talk in game. Optional." },
        { name: "First hour", value: "Claim land with the golden shovel from your starter kit. Invited by a friend? Type `/invitedby <their name>` now: you get $250 after 2 hours, and it counts as an invite for them. Bring friends yourself: $100 at 1, $200 more at 3, $350 more at 5 (`/invites`)." },
        { name: "Money", value: "`/sell hand` for crops and mob drops, chest shops for everything else, and `/vote` once a day for $250 + 100 claim blocks." },
      )],
    }),
  },
  {
    key: "linkAccount",
    channel: "linkAccount",
    theme: ["link-account", COLORS.sky],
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
    theme: ["roles", COLORS.violet],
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
    theme: ["support", COLORS.aurora],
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
  { key: "apply", channel: "apply", theme: ["apply", COLORS.aurora], build: (ctx) => applyPanel(ctx.store.get().applications.open) },
  {
    key: "suggestions",
    channel: "suggestions",
    theme: ["suggestions", COLORS.violet],
    build: () => ({
      embeds: [brandEmbed().setTitle("💡 Suggestions").setDescription(
        "Post **one idea per message**. Everyone votes with 👍 👎 and you can discuss it in the thread the bot opens.\nIdeas for a new **law** go in 🏛・town-hall (💡 Suggest a rule) or in game with `/laws suggest`: the most-voted one becomes a weekly law.",
      )],
    }),
  },
];

/** Only "this message is gone" means post a new one. On any other error a new one would be a duplicate. */
export function goneOrThrow(error: unknown): null {
  if (error instanceof DiscordAPIError && error.code === RESTJSONErrorCodes.UnknownMessage) return null;
  throw error;
}

/**
 * Posts a message once and edits it afterwards. Remembers the message ID under `key`.
 * With `unchanged`, an existing message is left as it is.
 */
export async function upsertMessage(
  ctx: Ctx, key: string, channelKey: ChannelKey, payload: MessageCreateOptions, unchanged = false,
): Promise<string | null> {
  const channel = await channelOf(ctx, channelKey);
  if (!channel || !("messages" in channel)) return null;
  const savedId = ctx.store.get().messages[key];
  if (savedId) {
    const existing = await channel.messages.fetch(savedId).catch(goneOrThrow);
    if (existing) {
      if (unchanged && existing.embeds.length) return existing.id;
      await existing.edit({ content: payload.content ?? null, embeds: payload.embeds ?? [], components: payload.components ?? [] });
      return existing.id;
    }
  }
  const sent = await channel.send({ ...payload, allowedMentions: { parse: [] } });
  ctx.store.update((s) => { s.messages[key] = sent.id; });
  return sent.id;
}

/** The finished message for a panel: its text plus the header picture. */
export function buildPanel(ctx: Ctx, panel: Panel): MessageCreateOptions {
  const payload = panel.build(ctx);
  return panel.theme ? withBanner(...panel.theme, payload) : payload;
}

/** Posts or refreshes one panel, for example after applications open or close. */
export async function publishPanel(ctx: Ctx, key: string): Promise<void> {
  const panel = PANELS.find((p) => p.key === key);
  if (!panel) return;
  const payload = buildPanel(ctx, panel);
  const hash = createHash("sha256").update(JSON.stringify([ctx.store.channel(panel.channel), payload])).digest("hex");
  const id = await upsertMessage(ctx, panel.key, panel.channel, payload, ctx.store.get().panelHashes[key] === hash);
  if (id && ctx.store.get().panelHashes[key] !== hash) ctx.store.update((s) => { s.panelHashes[key] = hash; });
}

/** Refreshes every panel, a few at a time. Returns the ones that didn't work; the rest are done. */
export async function publishPanels(ctx: Ctx, progress: (text: string) => void = () => undefined): Promise<string[]> {
  const failed: string[] = [];
  let done = 0;
  await inParallel(PANELS, async (panel) => {
    try {
      await publishPanel(ctx, panel.key);
    } catch (error) {
      console.warn(`/setup: message ${panel.key} failed:`, error);
      failed.push(`Message in ${panel.key}: ${explain(error)}`);
    }
    progress(`Messages ${++done}/${PANELS.length}`);
  });
  return failed;
}
