/**
 * Who may use which command, in one place.
 *
 * Discord hides a slash command from people without its "default member permissions", but the bot itself used to
 * check only "has the Staff role". Text commands (!ban) have no such hiding at all, so every Helper, Developer
 * and Trial Mod could ban. Now both kinds ask this file, and the slash command's own definition is the rule.
 */
import { PermissionFlagsBits, type GuildMember } from "discord.js";
import { commands } from "./commands/definitions.js";

const REQUIRED = new Map<string, bigint>(
  commands.flatMap((c) => (c.default_member_permissions ? [[c.name, BigInt(c.default_member_permissions)] as const] : [])),
);

/** Text commands whose slash version has another name. */
const SAME_AS: Record<string, string> = { gend: "giveaway", greroll: "giveaway" };

/** True if this member has the Discord permissions the command needs. Commands for everyone are always true. */
export function mayUse(member: Pick<GuildMember, "permissions">, command: string): boolean {
  const need = REQUIRED.get(SAME_AS[command] ?? command);
  return need === undefined || member.permissions.has(need);
}

/**
 * /mc subcommands, same ladder as in game (luckperms-setup.txt): Helpers warn and kick,
 * Trial Mods also tempban, Mods and up ban and unban.
 */
export function mayPunishInGame(member: Pick<GuildMember, "permissions">, action: string, isTrialMod: boolean): boolean {
  if (member.permissions.has(PermissionFlagsBits.BanMembers)) return true;
  if (action === "tempban") return isTrialMod;
  return action === "warn" || action === "kick";
}
