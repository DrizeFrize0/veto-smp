/**
 * The ℹ・about-us panel: who we are, how Veto works, and every link (website, Discord, social media).
 * Admins add social accounts with /socials set. They're saved in state.json and the panel updates straight away,
 * so a new account never needs a code change.
 */
import {
  ActionRowBuilder, ButtonBuilder, ButtonStyle, MessageFlags, type ChatInputCommandInteraction, type MessageCreateOptions,
} from "discord.js";
import { SERVER_ADDRESS, WEBSITE, brandEmbed } from "../brand.js";
import type { Ctx } from "../context.js";

/** Friday 1 January 2027, 6 PM Amman. Same moment as launchAt in site/config.js. */
export const LAUNCH = 1798815600;

/** name shown, emoji, and the only websites a link may point to (so a typo or a fake link can't go up). */
export const SOCIALS = {
  tiktok: { name: "TikTok", emoji: "🎵", hosts: ["tiktok.com"] },
  youtube: { name: "YouTube", emoji: "▶️", hosts: ["youtube.com", "youtu.be"] },
  instagram: { name: "Instagram", emoji: "📷", hosts: ["instagram.com"] },
  x: { name: "X", emoji: "🐦", hosts: ["x.com", "twitter.com"] },
  twitch: { name: "Twitch", emoji: "🟣", hosts: ["twitch.tv"] },
} as const;
export type Social = keyof typeof SOCIALS;

/** The clean link if it's really on that platform, else null. "tiktok.com/@veto" works without https://. Pure, tested. */
export function socialUrl(social: Social, input: string): string | null {
  const text = input.trim();
  let url: URL;
  try {
    url = new URL(/^https?:\/\//i.test(text) ? text : `https://${text}`);
  } catch {
    return null;
  }
  const host = url.hostname.replace(/^(www|m)\./, "");
  if (!(SOCIALS[social].hosts as readonly string[]).includes(host) || url.pathname === "/" || url.username || url.port) return null;
  // Share links carry tracking (?_r=1&_t=...). The page itself never needs it.
  return `https://${url.hostname}${url.pathname.replace(/\/+$/, "")}`.slice(0, 512);
}

export function aboutPanel(ctx: Ctx): MessageCreateOptions {
  const saved = ctx.store.get().socials;
  const socials = (Object.keys(SOCIALS) as Social[]).flatMap((key) => (saved[key] ? [{ ...SOCIALS[key], url: saved[key] }] : []));
  const link = (label: string, emoji: string, url: string) => new ButtonBuilder().setStyle(ButtonStyle.Link).setLabel(label).setEmoji(emoji).setURL(url);
  const row = (buttons: ButtonBuilder[]) => new ActionRowBuilder<ButtonBuilder>().addComponents(buttons);
  const embed = brandEmbed().setTitle("ℹ️ About Veto SMP").setDescription(
    "**Minecraft survival where the players vote on the rules, and the mayor can veto them.** We're a small team, " +
      "and we make our own plugin, bot, website and spawn.",
  ).addFields(
    { name: "👑 What makes us different", value: "Every week a new law changes the game, like double ore or no sleeping. Every month you elect a mayor who gets 2 vetoes. Bad mayor? Vote them out." },
    { name: "⛏ What you'll find", value: "Land claims, player shops, clans, quests, PvP you can switch off, and an event every Saturday at 7 PM (Amman). Nothing pay-to-win." },
    { name: "📅 Season 1", value: `Launch: <t:${LAUNCH}:F> (<t:${LAUNCH}:R>)` },
    { name: "🎮 Server", value: `\`${SERVER_ADDRESS}\`\nJava Edition`, inline: true },
    { name: "🌐 Website", value: "[vetosmp.net](https://vetosmp.net)", inline: true },
    { name: "💬 Invite friends", value: "[vetosmp.net/discord](https://vetosmp.net/discord)", inline: true },
    { name: "📱 Follow us", value: socials.map((s) => `${s.emoji} [${s.name}](${s.url})`).join(" · ") || "Coming soon: TikTok, YouTube and Instagram." },
    { name: "✉️ Talk to us", value: `Open a ticket in <#${ctx.store.channel("support")}>. Want to help run Veto? <#${ctx.store.channel("apply")}>. Make videos? Post them in <#${ctx.store.channel("creators")}>.` },
  );
  const rows = [row([
    link("Website", "🌐", WEBSITE), link("Guide", "📘", `${WEBSITE}/guide.html`), link("Town Hall", "🏛", `${WEBSITE}/town.html`), link("Live stats", "📊", `${WEBSITE}/live.html`),
  ])];
  if (socials.length) rows.push(row(socials.map((s) => link(s.name, s.emoji, s.url))));
  return { embeds: [embed], components: rows };
}

/** /socials set|remove. index.ts already checked they are an admin (permissions.ts). */
export async function handleSocialsCommand(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  if (!interaction.inCachedGuild()) return;
  await interaction.deferReply({ flags: MessageFlags.Ephemeral });
  const social = interaction.options.getString("platform", true) as Social;
  const { name, hosts } = SOCIALS[social];
  let done = `✅ ${name} removed.`;
  if (interaction.options.getSubcommand() === "set") {
    const url = socialUrl(social, interaction.options.getString("link", true));
    if (!url) return void (await interaction.editReply(`❌ That isn't a ${name} link. Copy your profile's link: it should start with https://${hosts[0]}/`));
    ctx.store.update((s) => { s.socials[social] = url; });
    done = `✅ ${name} is now <${url}>.`;
  } else {
    ctx.store.update((s) => { delete s.socials[social]; });
  }
  const { publishPanel } = await import("../setup/panels.js");
  await publishPanel(ctx, "about");
  const channel = ctx.store.channel("about");
  await interaction.editReply(channel ? `${done} <#${channel}> is updated.` : `${done} It shows up once you run /setup, which makes the about-us channel.`);
}
