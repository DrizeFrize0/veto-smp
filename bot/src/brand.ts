/** Veto SMP ice-blue brand. Source of truth: brand/BRAND-KIT.txt in the repo. */
import { EmbedBuilder } from "discord.js";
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
} as const;

export const EMBED = COLORS.royal;
export const SERVER_ADDRESS = "play.vetosmp.net";
export const WEBSITE = "https://vetosmp.net";

/** Footer every branded embed carries: "❄ Veto SMP · play.vetosmp.net", or "❄ Veto SMP · <extra>". */
export function brandFooter(extra?: string): { text: string } {
  return { text: `❄ Veto SMP · ${extra ?? SERVER_ADDRESS}`.slice(0, 2048) };
}

/** A royal-blue embed with the Veto footer. Use this for anything players see, so the look stays consistent. */
export function brandEmbed(color: number = EMBED): EmbedBuilder {
  return new EmbedBuilder().setColor(color).setFooter(brandFooter());
}
