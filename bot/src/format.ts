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
    case "death": {
      const message = str(event.data.message);
      return message ? clip(`💀 ${defuseMentions(escapeMarkdown(message))}`) : null;
    }
    default:
      return null;
  }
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
