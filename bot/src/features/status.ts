/** A live status message in the server-status channel, the bot's "Playing 3/50" line, and staff alerts when the server goes down. */
import { ActivityType, EmbedBuilder, type MessageCreateOptions } from "discord.js";
import { COLORS, SERVER_ADDRESS, brandEmbed, brandFooter } from "../brand.js";
import type { Ctx } from "../context.js";
import { postTo } from "../context.js";
import { upsertMessage } from "../setup/panels.js";
import type { OnlinePlayers } from "../vetocore.js";

const DOWN_AFTER = 3; // failed checks in a row (1 per minute) before staff get an alert

export function renderStatus(players: OnlinePlayers | null, now: Date): MessageCreateOptions {
  const embed = brandEmbed().setTimestamp(now).setFooter(brandFooter("Updates every minute"));
  if (!players) {
    return { embeds: [embed.setColor(COLORS.red).setTitle("🔴 Veto SMP is offline").setDescription("Probably a restart. Check back in a few minutes.")] };
  }
  const names = players.players.map((p) => p.name.replace(/_/g, "\\_"));
  const list = names.length === 0 ? "Nobody right now. Be the first!" : names.join(", ").slice(0, 1000);
  return {
    embeds: [embed.setColor(COLORS.green).setTitle("🟢 Veto SMP is online").addFields(
      { name: "Players", value: `${players.online}/${players.max}`, inline: true },
      { name: "Address", value: `\`${SERVER_ADDRESS}\``, inline: true },
      { name: "Online now", value: list },
    )],
  };
}

export class StatusTracker {
  private failures = 0;
  private downSince: Date | null = null;

  /** Returns "down" or "up" when staff should hear about it, else null. */
  record(ok: boolean, now: Date): { change: "down" } | { change: "up"; minutes: number } | null {
    if (ok) {
      this.failures = 0;
      if (!this.downSince) return null;
      const minutes = Math.round((now.getTime() - this.downSince.getTime()) / 60000);
      this.downSince = null;
      return { change: "up", minutes };
    }
    this.failures++;
    if (this.failures === DOWN_AFTER) {
      this.downSince = new Date(now.getTime() - (DOWN_AFTER - 1) * 60000);
      return { change: "down" };
    }
    return null;
  }
}

export function startStatusLoop(ctx: Ctx) {
  const tracker = new StatusTracker();
  const tick = async () => {
    const now = new Date();
    const players = await ctx.api.players().catch(() => null);
    ctx.client.user?.setActivity(players ? `${players.online}/${players.max} on Veto SMP` : "Server offline",
      { type: players ? ActivityType.Playing : ActivityType.Watching });
    await upsertMessage(ctx, "status", "serverStatus", renderStatus(players, now)).catch(() => undefined);
    const alert = tracker.record(players !== null, now);
    if (alert?.change === "down") {
      const staff = ctx.store.role("staff");
      await postTo(ctx, "staffLog", {
        content: `🔴 ${staff ? `<@&${staff}> ` : ""}The Minecraft server hasn't answered for ${DOWN_AFTER} minutes.`,
        allowedMentions: { roles: staff ? [staff] : [] },
      });
    } else if (alert?.change === "up") {
      await postTo(ctx, "staffLog", `🟢 The Minecraft server is back (down about ${alert.minutes} min).`);
    }
  };
  void tick();
  return setInterval(() => void tick(), 60_000);
}
