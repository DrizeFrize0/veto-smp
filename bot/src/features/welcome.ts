/** New members: Member role, a hello in general. Plus the ping-role buttons. */
import { MessageFlags, type ButtonInteraction, type GuildMember } from "discord.js";
import type { Ctx } from "../context.js";
import { postTo } from "../context.js";
import { syncLinkedRoles } from "../commands/link.js";
import type { RoleKey } from "../setup/layout.js";

export const PING_ROLES: RoleKey[] = ["pingEvents", "pingVote", "pingDevlog"];

export async function onMemberJoin(ctx: Ctx, member: GuildMember) {
  if (member.user.bot || member.guild.id !== ctx.config.guildId) return;
  const memberRole = ctx.store.role("member");
  if (memberRole) await member.roles.add(memberRole, "New member").catch((e) => console.warn("Member role:", (e as Error).message));
  await syncLinkedRoles(ctx, member); // someone who left and came back gets Linked/Founder again
  const start = ctx.store.channel("welcome");
  await postTo(ctx, "general", {
    content: `👋 Welcome ${member}! You're member **#${member.guild.memberCount}**. Start here: ${start ? `<#${start}>` : "the welcome channel"}`,
    allowedMentions: { users: [member.id] },
  });
}

export async function handleRoleButton(ctx: Ctx, interaction: ButtonInteraction, key: string) {
  if (!interaction.inCachedGuild() || !PING_ROLES.includes(key as RoleKey)) return;
  const roleId = ctx.store.role(key as RoleKey);
  if (!roleId) {
    await interaction.reply({ content: "That role isn't set up yet. Ask staff to run /setup.", flags: MessageFlags.Ephemeral });
    return;
  }
  const has = interaction.member.roles.cache.has(roleId);
  if (has) await interaction.member.roles.remove(roleId, "Role button");
  else await interaction.member.roles.add(roleId, "Role button");
  await interaction.reply({ content: has ? `Removed <@&${roleId}>.` : `Added <@&${roleId}>.`, flags: MessageFlags.Ephemeral });
}
