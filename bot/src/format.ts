/** Turns VetoCore events into Discord messages. Pure functions, so they're easy to test. */

export interface ServerEvent {
  type: string;
  data: Record<string, unknown>;
  time?: number;
}

const MAX_DISCORD = 1900;

/** Escapes Discord markdown so a player can't bold, hide or spoiler text in the bridge. */
export function escapeMarkdown(text: string): string {
  return text.replace(/([\\*_`~|>#\-\[\]()])/g, "\\$1");
}

/** Removes @everyone/@here and user/role mention syntax as a second safety net. */
export function defuseMentions(text: string): string {
  return text.replace(/@(everyone|here)/gi, "@​$1").replace(/<@[!&]?(\d+)>/g, "@$1");
}

function str(value: unknown): string {
  return typeof value === "string" ? value : "";
}

function clip(text: string, max = MAX_DISCORD): string {
  return text.length <= max ? text : `${text.slice(0, max - 1)}…`;
}

/** Returns the line to post in the bridge channel, or null for events we don't show. */
export function formatEvent(event: ServerEvent): string | null {
  if (event.type === "vote_start" || event.type === "vote_end") return formatVote(event);
  if (event.type === "end_open") return "🐉 **The End is now open!** Find a stronghold, the dragon is waiting.";
  if (["guard", "warn", "event", "anticheat_alert", "anticheat_punish"].includes(event.type)) return null; // staff-only, see formatGuard
  const name = escapeMarkdown(str(event.data.name));
  if (!name) return null;
  switch (event.type) {
    case "chat": {
      const message = str(event.data.message);
      if (!message) return null;
      return clip(`**${name}**: ${defuseMentions(escapeMarkdown(message))}`);
    }
    case "join":
      return `🟢 **${name}** joined (${Number(event.data.online) || 0} online)`;
    case "quit":
      return `🔴 **${name}** left (${Math.max(0, Number(event.data.online) || 0)} online)`;
    case "server_vote": {
      const service = str(event.data.service).replace(/[^A-Za-z0-9 ._-]/g, "").slice(0, 40).trim().replace(/_/g, "\\_") || "a server list";
      const month = Number(event.data.month) || 0;
      const count = month > 1 ? ` (${month} this month)` : "";
      return `🗳 **${name}** voted for Veto on ${service}${count}. Type \`/vote\` in game for rewards!`;
    }
    case "invite_reward": {
      const inviter = escapeMarkdown(str(event.data.inviter));
      return inviter ? `🤝 **${inviter}** brought **${name}** to Veto! Invite a friend: they type \`/invitedby <your name>\` in game.` : null;
    }
    case "death": {
      const message = str(event.data.message);
      return message ? clip(`💀 ${defuseMentions(escapeMarkdown(message))}`) : null;
    }
    default:
      return null;
  }
}

/** Weekly event reminders for #events. Only the day-before and start reminders go to Discord. */
export function formatEventReminder(event: ServerEvent): string | null {
  if (event.type !== "event") return null;
  const name = escapeMarkdown(str(event.data.name));
  if (!name) return null;
  const description = defuseMentions(escapeMarkdown(str(event.data.description)));
  const meet = defuseMentions(escapeMarkdown(str(event.data.meet)));
  const start = Math.floor((Number(event.data.start) || 0) / 1000);
  switch (str(event.data.stage)) {
    case "day":
      return clip(`🏆 **Tomorrow: ${name}** at <t:${start}:t> your time (<t:${start}:R>)\n${description}\n${meet}`.trim());
    case "start":
      return clip(`🏆 **${name} is starting now!** Join \`play.vetosmp.net\`. ${meet}`.trim());
    default:
      return null;
  }
}

/** In-game /warn, for #mod-log. */
export function formatWarn(event: ServerEvent): string | null {
  if (event.type !== "warn") return null;
  const name = escapeMarkdown(str(event.data.name));
  if (!name) return null;
  const reason = defuseMentions(escapeMarkdown(str(event.data.reason))) || "No reason";
  const staff = escapeMarkdown(str(event.data.staff)) || "Staff";
  const count = Number(event.data.count) || 1;
  const action = str(event.data.action);
  const extra = action ? `\n↳ Auto: \`${action.replace(/`/g, "'")}\`` : "";
  return clip(`⚠️ **${staff}** warned **${name}** in game (${count} recent): ${reason}${extra}`);
}

/** VPN blocks and alt alerts from VetoCore, for the staff log. Never shown in public channels. */
export function formatGuard(event: ServerEvent): string | null {
  if (event.type !== "guard") return null;
  const name = escapeMarkdown(str(event.data.name));
  const detail = defuseMentions(escapeMarkdown(str(event.data.detail)));
  if (!name) return null;
  switch (str(event.data.kind)) {
    case "vpn":
      return `🛡️ **${name}** was blocked from joining: ${detail || "VPN/proxy"}.`;
    case "banned_alt":
      return clip(`⚠️ **${name}** shares an IP with a **banned** account: ${detail}. Check with \`/alts ${name}\`.`);
    case "alt":
      return clip(`👥 **${name}** shares an IP with: ${detail}.`);
    default:
      return null;
  }
}

function strings(value: unknown): string[] {
  return Array.isArray(value) ? value.filter((v): v is string => typeof v === "string") : [];
}

/** Veto Vote announcements for the bridge channel. */
function formatVote(event: ServerEvent): string | null {
  const options = strings(event.data.options).map((o) => defuseMentions(escapeMarkdown(o)));
  if (options.length === 0) return null;
  if (event.type === "vote_start") {
    const list = options.map((o, i) => `**${i + 1}.** ${o}`).join("\n");
    return clip(`🗳️ **A new Veto Vote is open!** Pick next week's rule in game with \`/veto\`.\n${list}`);
  }
  const tally = Array.isArray(event.data.tally) ? event.data.tally.map((n) => Number(n) || 0) : [];
  const winner = defuseMentions(escapeMarkdown(str(event.data.winner)));
  const lines = options.map((o, i) => `${o}: ${tally[i] ?? 0}`).join("\n");
  return clip(`🏆 **Veto Vote closed.** This week: **${winner}** (${Number(event.data.votes) || 0} votes)\n${lines}`);
}

/** Cleans a Discord message before it's shown in game. Returns null if nothing is left. */
export function discordToGame(content: string, attachments: number): string | null {
  let text = content
    .replace(/<a?:(\w+):\d+>/g, ":$1:") // custom emoji -> :name:
    .replace(/<@[!&]?\d+>/g, "@someone")
    .replace(/<#\d+>/g, "#channel")
    .replace(/\s+/g, " ")
    .trim();
  if (attachments > 0) text = `${text} [${attachments === 1 ? "image" : `${attachments} files`}]`.trim();
  if (!text) return null;
  return text.length <= 256 ? text : `${text.slice(0, 255)}…`;
}

/** Last month's top voters, posted once a month in #announcements. */
export function formatVoteMonth(event: ServerEvent): string | null {
  if (event.type !== "vote_month") return null;
  const month = str(event.data.month);
  const match = /^(\d{4})-(\d{2})$/.exec(month);
  if (!match) return null;
  const label = new Date(Date.UTC(Number(match[1]), Number(match[2]) - 1, 1))
    .toLocaleString("en-GB", { month: "long", year: "numeric", timeZone: "UTC" });
  const rows = Array.isArray(event.data.top) ? event.data.top : [];
  const medals = ["🥇", "🥈", "🥉"];
  const lines = rows
    .slice(0, 3)
    .map((row, i) => {
      const r = (row ?? {}) as Record<string, unknown>;
      const name = escapeMarkdown(str(r.name));
      const votes = Number(r.votes) || 0;
      return name ? `${medals[i]} **${name}**: ${votes} vote${votes === 1 ? "" : "s"}` : null;
    })
    .filter((line): line is string => line !== null);
  if (lines.length === 0) return null;
  return clip(`🗳 **Top voters of ${label}**\n${lines.join("\n")}\nEvery vote helps new players find Veto. Thank you! Vote with \`/vote\` in game.`);
}
