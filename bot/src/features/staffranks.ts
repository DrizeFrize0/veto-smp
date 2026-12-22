/**
 * /staff: one command for the whole staff ladder (admins only).
 * - set: gives the rank AND the Staff role in one go, and takes the old ladder rank away. The media ranks
 *   work the same way. Developer and Builder sit beside both, so someone can be Moderator + Builder.
 * - remove: takes every staff role away.
 * - list: who has what, plus mistakes like "has a rank but not Staff".
 * Rank sync (ranksync.ts) sees the role change and does the same in game for linked players.
 */
import { MessageFlags, PermissionFlagsBits, type ChatInputCommandInteraction, type GuildMember } from "discord.js";
import { COLORS, brandEmbed, brandFooter, staffEmbed } from "../brand.js";
import type { Ctx } from "../context.js";
import { postTo } from "../context.js";
import { ROLES, type RoleKey } from "../setup/layout.js";

/** Highest first. You hold one of these at a time. Same order as the "staff" track in luckperms-setup.txt. */
export const LADDER = ["headManager", "admin", "srMod", "mod", "trialMod", "helper"] as const satisfies readonly RoleKey[];
/** The media team's own ladder. One at a time too, and fine next to a staff rank. */
export const MEDIA = ["srMedia", "media", "jrMedia"] as const satisfies readonly RoleKey[];
/** Held next to a ladder rank, or alone. */
export const SIDE = ["dev", "builder"] as const satisfies readonly RoleKey[];
export type StaffRank = (typeof LADDER)[number] | (typeof MEDIA)[number] | (typeof SIDE)[number];
export const STAFF_RANKS: readonly StaffRank[] = ["headManager", "admin", "dev", "srMod", "mod", "trialMod", "helper", ...MEDIA, "builder"];

/** Only the owner hands these out or takes them away. */
const OWNER_ONLY: readonly RoleKey[] = ["headManager", "admin", "dev"];

/** Builders build and the media team posts. They don't see tickets or logs, so they don't get the Staff role. */
const NO_STAFF: readonly RoleKey[] = ["builder", ...MEDIA];
const needsStaff = (keys: Iterable<RoleKey>) => [...keys].some((k) => !NO_STAFF.includes(k) && (STAFF_RANKS as readonly RoleKey[]).includes(k));

export const roleName = (key: RoleKey) => ROLES.find((r) => r.key === key)!.name;

/** Which roles to add and remove to give someone `rank` (null = take them off staff). Pure, tested. */
export function rankChange(has: ReadonlySet<RoleKey>, rank: StaffRank | null): { add: RoleKey[]; remove: RoleKey[] } {
  const want = new Set<RoleKey>([...has].filter((k) => (STAFF_RANKS as readonly RoleKey[]).includes(k)));
  if (rank === null) want.clear();
  else {
    for (const ladder of [LADDER, MEDIA] as readonly (readonly RoleKey[])[]) {
      if (ladder.includes(rank)) ladder.forEach((k) => want.delete(k));
    }
    want.add(rank);
  }
  if (needsStaff(want)) want.add("staff");
  const managed: RoleKey[] = [...STAFF_RANKS, "staff"];
  return { add: managed.filter((k) => want.has(k) && !has.has(k)), remove: managed.filter((k) => !want.has(k) && has.has(k)) };
}

export interface Actor { isOwner: boolean; isAdmin: boolean; isSelf: boolean }

/** Why this rank change isn't allowed, or null. Admins manage up to Sr. Moderator and the media team; the rest is the owner's call. */
export function rankBlock(actor: Actor, targetIsOwner: boolean, has: ReadonlySet<RoleKey>, rank: StaffRank | null): string | null {
  if (!actor.isOwner && !actor.isAdmin) return "Admins only.";
  if (targetIsOwner) return "That's the owner. Owner isn't a staff rank you can change.";
  if (actor.isOwner) return null;
  if (actor.isSelf) return "You can't change your own rank. Ask the owner.";
  if (OWNER_ONLY.some((k) => has.has(k))) return "Only the owner can change a Head Manager, Admin or Developer.";
  if (rank && OWNER_ONLY.includes(rank)) return "Only the owner can make someone Head Manager, Admin or Developer.";
  return null;
}

/** Role mistakes worth fixing. Pure, tested. */
export function rankProblems(has: ReadonlySet<RoleKey>): string[] {
  const out: string[] = [];
  const ladder = LADDER.filter((k) => has.has(k));
  if (ladder.length > 1) out.push(`has ${ladder.length} ladder ranks (${ladder.map(roleName).join(", ")})`);
  const media = MEDIA.filter((k) => has.has(k));
  if (media.length > 1) out.push(`has ${media.length} media ranks (${media.map(roleName).join(", ")})`);
  if (needsStaff(has) && !has.has("staff")) out.push("has a rank but not the Staff role");
  if (has.has("staff") && !has.has("owner") && !needsStaff(has)) out.push("has the Staff role but no rank that needs it");
  return out;
}

function keysOf(ctx: Ctx, member: GuildMember): Set<RoleKey> {
  const saved = ctx.store.get().roles;
  return new Set((Object.entries(saved) as [RoleKey, string | undefined][]).filter(([, id]) => id && member.roles.cache.has(id)).map(([k]) => k));
}

export async function handleStaffRankCommand(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  if (!interaction.inCachedGuild()) return;
  await interaction.deferReply({ flags: MessageFlags.Ephemeral });
  const guild = interaction.guild;
  const isOwner = (m: GuildMember) => m.id === guild.ownerId || keysOf(ctx, m).has("owner");
  const actor = { isOwner: isOwner(interaction.member), isAdmin: interaction.member.permissions.has(PermissionFlagsBits.Administrator) };
  if (!actor.isOwner && !actor.isAdmin) return void (await interaction.editReply("Admins only."));
  const sub = interaction.options.getSubcommand();

  if (sub === "list") {
    const members = [...(await guild.members.fetch()).values()].filter((m) => !m.user.bot).map((m) => ({ m, has: keysOf(ctx, m) }));
    const embed = brandEmbed(COLORS.sky).setTitle("🛡 Staff team").setFooter(brandFooter("/staff set · /staff remove"));
    for (const key of ["owner", ...STAFF_RANKS] as RoleKey[]) {
      const holders = members.filter(({ has }) => has.has(key));
      if (holders.length) embed.addFields({ name: `${roleName(key)} (${holders.length})`, value: holders.map(({ m }) => `${m}`).join(" ").slice(0, 1024) });
    }
    if (!embed.data.fields?.length) embed.setDescription("Nobody has a staff rank yet. Add someone with `/staff set`.");
    const problems = members.flatMap(({ m, has }) => rankProblems(has).map((p) => `• ${m} ${p}`));
    if (problems.length) embed.addFields({ name: "⚠️ Fix these", value: `${problems.join("\n").slice(0, 900)}\nRun \`/staff set\` with their real rank, or \`/staff remove\`.` });
    return void (await interaction.editReply({ embeds: [embed], allowedMentions: { parse: [] } }));
  }

  const target = await guild.members.fetch(interaction.options.getUser("user", true).id).catch(() => null);
  if (!target) return void (await interaction.editReply("They're not in this Discord."));
  if (target.user.bot) return void (await interaction.editReply("That's a bot."));
  const rank = sub === "set" ? (interaction.options.getString("rank", true) as StaffRank) : null;
  const reason = interaction.options.getString("reason");
  const has = keysOf(ctx, target);
  const blocked = rankBlock({ ...actor, isSelf: target.id === interaction.user.id }, isOwner(target), has, rank);
  if (blocked) return void (await interaction.editReply(`❌ ${blocked}`));

  const { add, remove } = rankChange(has, rank);
  if (!add.length && !remove.length) return void (await interaction.editReply(rank ? `They're already ${roleName(rank)}.` : "They have no staff roles."));
  const missing = add.filter((k) => !ctx.store.role(k));
  if (missing.length) return void (await interaction.editReply(`❌ I don't have these roles yet: ${missing.map(roleName).join(", ")}. Run /setup first.`));

  // One edit, so rank sync sees a single change and nobody is left half promoted.
  const removeIds = new Set(remove.map((k) => ctx.store.role(k)));
  const next = [...target.roles.cache.keys()].filter((id) => id !== guild.id && !removeIds.has(id)).concat(add.map((k) => ctx.store.role(k)!));
  const ok = await target.roles.set(next, `/staff ${sub} by ${interaction.user.username}${reason ? `: ${reason}` : ""}`.slice(0, 512)).then(() => true, () => false);
  if (!ok) return void (await interaction.editReply("❌ Discord refused. Drag the Veto bot role to the top in Server Settings → Roles and try again."));

  const list = (keys: RoleKey[]) => keys.map(roleName).join(", ") || "nothing";
  await postTo(ctx, "staffLog", {
    embeds: [staffEmbed(rank ? COLORS.green : COLORS.red, rank ? `🎖 ${roleName(rank)}: ${target.user.username}` : `📤 Off the staff team: ${target.user.username}`)
      .setThumbnail(target.displayAvatarURL())
      .addFields(
        { name: "Who", value: `${target}`, inline: true }, { name: "By", value: `${interaction.user}`, inline: true },
        { name: "Added", value: list(add), inline: true }, { name: "Removed", value: list(remove), inline: true },
        ...(reason ? [{ name: "Reason", value: reason }] : []),
      )],
  });
  await interaction.editReply({
    content: `✅ ${target}: added ${list(add)}, removed ${list(remove)}. If their Minecraft is linked, the game rank follows (watch #staff-log).`,
    allowedMentions: { parse: [] },
  });
}
