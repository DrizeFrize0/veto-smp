/**
 * /cleanup: after /setup builds the new layout, old channels and roles are still there.
 * This lists them and lets an admin archive (default, keeps history) or delete them.
 */
import {
  ActionRowBuilder, ButtonBuilder, ButtonStyle, ChannelType, MessageFlags, PermissionFlagsBits,
  type ButtonInteraction, type ChatInputCommandInteraction, type Guild,
} from "discord.js";
import type { Ctx } from "../context.js";
import { missingPowers, snapshot } from "./apply.js";
import type { ChannelSnapshot, RoleSnapshot, Snapshot } from "./plan.js";
import type { State } from "./state.js";

export const ARCHIVE_NAME = "📦 Archive";

export interface Leftovers { channels: ChannelSnapshot[]; roles: RoleSnapshot[] }

/**
 * Everything /setup doesn't own. Pure, tested.
 * Never touches: layout channels and roles, ticket channels, the archive, threads,
 * Discord's required channels (rules / updates / system), bot and booster roles.
 */
export function findLeftovers(snap: Snapshot, state: State, protectedIds: string[] = []): Leftovers {
  const keep = new Set<string>([
    ...Object.values(state.channels), ...Object.values(state.categories), ...protectedIds,
  ].filter((id): id is string => !!id));
  const archive = state.archiveCategory;
  if (archive) keep.add(archive);
  const ticketsCategory = state.categories.tickets;
  const categoryIds = new Set(snap.channels.filter((c) => c.kind === "category").map((c) => c.id));

  const channels = snap.channels.filter((c) => {
    if (keep.has(c.id)) return false;
    if (c.parentId && !categoryIds.has(c.parentId)) return false; // a thread
    if (c.parentId && (c.parentId === ticketsCategory || c.parentId === archive)) return false;
    return true;
  });
  const keepRoles = new Set(Object.values(state.roles).filter(Boolean));
  const roles = snap.roles.filter((r) => !r.managed && !keepRoles.has(r.id));
  return { channels, roles };
}

/** Old channels that are now empty categories get deleted instead of archived. */
function sortForArchive(left: Leftovers) {
  return {
    move: left.channels.filter((c) => c.kind !== "category"),
    emptyCategories: left.channels.filter((c) => c.kind === "category"),
  };
}

function leftoversOf(ctx: Ctx, guild: Guild): Leftovers {
  const protectedIds = [guild.rulesChannelId, guild.publicUpdatesChannelId, guild.systemChannelId, guild.safetyAlertsChannelId]
    .filter((id): id is string => !!id);
  return findLeftovers(snapshot(guild), ctx.store.get(), protectedIds);
}

function describe(left: Leftovers): string {
  const icon = (c: ChannelSnapshot) => (c.kind === "category" ? "📁" : c.kind === "voice" ? "🔊" : "#");
  const lines = [
    ...left.channels.map((c) => `${icon(c)} ${c.name}`),
    ...left.roles.map((r) => `@ ${r.name}`),
  ];
  const text = lines.join("\n");
  return text.length > 1500 ? `${text.slice(0, 1500)}\n…` : text;
}

function isAdmin(interaction: ChatInputCommandInteraction<"cached"> | ButtonInteraction<"cached">) {
  return interaction.member.permissions.has(PermissionFlagsBits.Administrator);
}

export async function handleCleanup(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  if (!interaction.inCachedGuild()) return;
  if (!ctx.store.get().channels.welcome) {
    return interaction.reply({ content: "Run /setup first, so I know which channels are the new ones.", flags: MessageFlags.Ephemeral });
  }
  await interaction.guild.channels.fetch();
  await interaction.guild.roles.fetch();
  const left = leftoversOf(ctx, interaction.guild);
  if (!left.channels.length && !left.roles.length) {
    return interaction.reply({ content: "✨ Nothing old left. The server only has the new layout.", flags: MessageFlags.Ephemeral });
  }
  const row = new ActionRowBuilder<ButtonBuilder>().addComponents(
    new ButtonBuilder().setCustomId("cleanup:archive").setStyle(ButtonStyle.Primary).setLabel("Archive channels (keeps history)"),
    new ButtonBuilder().setCustomId("cleanup:delete").setStyle(ButtonStyle.Danger).setLabel("Delete everything listed"),
  );
  return interaction.reply({
    content:
      `**Not in the new layout (${left.channels.length} channels, ${left.roles.length} roles):**\n\`\`\`\n${describe(left)}\n\`\`\`\n` +
      `**Archive** moves the channels into a hidden **${ARCHIVE_NAME}** category only staff can read. Nothing is lost, and you can drag any back. Old roles are left alone.\n` +
      "**Delete** removes the channels *and* the roles for good, after one more confirm.",
    components: [row],
    flags: MessageFlags.Ephemeral,
  });
}

async function ensureArchive(ctx: Ctx, guild: Guild): Promise<string> {
  const saved = ctx.store.get().archiveCategory;
  if (saved && guild.channels.cache.has(saved)) return saved;
  const existing = guild.channels.cache.find((c) => c.type === ChannelType.GuildCategory && c.name === ARCHIVE_NAME);
  const staff = ctx.store.role("staff");
  const category = existing ?? await guild.channels.create({
    name: ARCHIVE_NAME,
    type: ChannelType.GuildCategory,
    position: 999,
    permissionOverwrites: [
      { id: guild.id, deny: [PermissionFlagsBits.ViewChannel] },
      ...(staff ? [{ id: staff, allow: [PermissionFlagsBits.ViewChannel], deny: [PermissionFlagsBits.SendMessages, PermissionFlagsBits.Connect] }] : []),
      { id: guild.members.me!.id, allow: [PermissionFlagsBits.ViewChannel, PermissionFlagsBits.ManageChannels] },
    ],
    reason: "/cleanup archive",
  });
  ctx.store.update((s) => { s.archiveCategory = category.id; });
  return category.id;
}

export async function handleCleanupButton(ctx: Ctx, interaction: ButtonInteraction, action: string) {
  if (!interaction.inCachedGuild()) return;
  if (!isAdmin(interaction)) return interaction.reply({ content: "Admins only.", flags: MessageFlags.Ephemeral });
  const problem = missingPowers(interaction.guild);
  if (problem) return interaction.reply({ content: problem, flags: MessageFlags.Ephemeral });

  if (action === "delete") {
    const row = new ActionRowBuilder<ButtonBuilder>().addComponents(
      new ButtonBuilder().setCustomId("cleanup:delete-confirm").setStyle(ButtonStyle.Danger).setLabel("Yes, delete forever"),
      new ButtonBuilder().setCustomId("cleanup:archive").setStyle(ButtonStyle.Secondary).setLabel("No, archive instead"),
    );
    return interaction.update({ content: "⚠️ **Are you sure?** Deleted channels and their messages can't come back.", components: [row] });
  }

  await interaction.update({ content: "⏳ Working…", components: [] });
  const guild = interaction.guild;
  await guild.channels.fetch();
  await guild.roles.fetch();
  const left = leftoversOf(ctx, guild);
  const reason = `/cleanup by ${interaction.user.username}`;
  const failed: string[] = [];
  let done = 0;

  if (action === "archive") {
    const archiveId = await ensureArchive(ctx, guild);
    const { move, emptyCategories } = sortForArchive(left);
    for (const c of move) {
      const channel = guild.channels.cache.get(c.id);
      if (!channel || channel.isThread() || !("setParent" in channel)) continue;
      await channel.setParent(archiveId, { lockPermissions: true, reason }).then(() => done++, () => failed.push(c.name));
    }
    for (const c of emptyCategories) {
      const stillHasKids = guild.channels.cache.some((x) => x.parentId === c.id);
      if (stillHasKids) continue;
      await guild.channels.delete(c.id, reason).then(() => done++, () => failed.push(c.name));
    }
    return interaction.editReply(
      `📦 Archived **${done}** old channels/categories into **${ARCHIVE_NAME}** (hidden, staff can read).` +
        (left.roles.length ? ` ${left.roles.length} old roles were left alone; run /cleanup again and pick Delete if you want them gone.` : "") +
        (failed.length ? `\n⚠️ Couldn't move: ${failed.join(", ")} (Discord may protect them, or my role is too low).` : ""),
    );
  }

  if (action === "delete-confirm") {
    // Children first, then categories.
    const ordered = [...left.channels.filter((c) => c.kind !== "category"), ...left.channels.filter((c) => c.kind === "category")];
    for (const c of ordered) await guild.channels.delete(c.id, reason).then(() => done++, () => failed.push(`#${c.name}`));
    const myTop = guild.members.me!.roles.highest.position;
    for (const r of left.roles) {
      const role = guild.roles.cache.get(r.id);
      if (!role || role.position >= myTop) { failed.push(`@${r.name}`); continue; }
      await role.delete(reason).then(() => done++, () => failed.push(`@${r.name}`));
    }
    return interaction.editReply(
      `🗑 Deleted **${done}** old channels and roles.` +
        (failed.length ? `\n⚠️ Couldn't delete: ${failed.join(", ")}. For roles, drag my role above them in Server Settings → Roles and run /cleanup again.` : ""),
    );
  }
}
