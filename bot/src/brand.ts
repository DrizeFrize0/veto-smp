/** Veto SMP ice-blue brand. Source of truth: brand/BRAND-KIT.txt in the repo. */
import { EmbedBuilder, type MessageCreateOptions } from "discord.js";
export const COLORS = {
  ice: 0xeaf6ff,
  navy: 0x0b2a4a,
  deepNavy: 0x0b3b66,
  royal: 0x1565c0, // embeds and buttons
  sky: 0x4fc3f7,
  iceBlue: 0xbfe9ff,
  tile: 0x4fa3d9,
  gold: 0xffd54f,
  green: 0x7ee2a8,
  red: 0xff5c7a,
  // Polar Night accents: one per kind of channel, so you can tell where you are from the embed's edge.
  aurora: 0x2ee6c5, // support and applications
  violet: 0xc09bff, // roles and community
} as const;

export const EMBED = COLORS.royal;
export const SERVER_ADDRESS = "play.vetosmp.net";
export const WEBSITE = "https://vetosmp.net";

/** Goes up when the banners are redrawn, so Discord fetches the new pictures instead of its saved copy. */
const BANNER_VERSION = 2;

/** Header pictures for the fixed panels: site/img/discord/<name>.jpg, drawn by brand/03-website-discord/banners.mjs. */
export const BANNERS = ["verify", "welcome", "rules", "guide", "how-to-join", "link-account", "roles", "support", "apply", "suggestions", "town-hall", "about-us"] as const;
export type Banner = (typeof BANNERS)[number];
export const bannerUrl = (banner: Banner) => `${WEBSITE}/img/discord/${banner}.jpg?v=${BANNER_VERSION}`;

/** Footer every branded embed carries: "❄ Veto SMP · play.vetosmp.net", or "❄ Veto SMP · <extra>". */
export function brandFooter(extra?: string): { text: string } {
  return { text: `❄ Veto SMP · ${extra ?? SERVER_ADDRESS}`.slice(0, 2048) };
}

/** A royal-blue embed with the Veto footer. Use this for anything players see, so the look stays consistent. */
export function brandEmbed(color: number = EMBED): EmbedBuilder {
  return new EmbedBuilder().setColor(color).setFooter(brandFooter());
}

/** An embed for the staff channels (logs, punishments, reviews): coloured by how serious it is, with the time. */
export function staffEmbed(color: number, title?: string): EmbedBuilder {
  const embed = new EmbedBuilder().setColor(color).setFooter(brandFooter("Staff")).setTimestamp();
  return title ? embed.setTitle(title.slice(0, 256)) : embed;
}

/** Puts a header picture on top of a panel. Both embeds share the accent colour, so they read as one card. */
export function withBanner(banner: Banner, accent: number, payload: MessageCreateOptions): MessageCreateOptions {
  const [first, ...rest] = payload.embeds ?? [];
  const body = first ? [EmbedBuilder.from(first as EmbedBuilder).setColor(accent), ...rest] : [];
  return { ...payload, embeds: [new EmbedBuilder().setColor(accent).setImage(bannerUrl(banner)), ...body] };
}
