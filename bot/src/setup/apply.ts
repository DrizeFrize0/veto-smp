/** Makes the real Discord server match layout.ts. Safe to run again and again. */
import { ChannelType, PermissionFlagsBits, type Guild, type GuildBasedChannel, type Role } from "discord.js";
import { BOOSTER_COLOR, LAYOUT, ROLES, type ChannelKey } from "./layout.js";
import { makePlan, overwritesFor, withExtra, type ChannelSnapshot, type Plan, type Snapshot } from "./plan.js";
import type { StateStore } from "./state.js";

export function snapshot(guild: Guild): Snapshot {
  const kindOf = (c: GuildBasedChannel): ChannelSnapshot["kind"] =>
    c.type === ChannelType.GuildCategory ? "category"
      : c.type === ChannelType.GuildText || c.type === ChannelType.GuildAnnouncement ? "text"
        : c.type === ChannelType.GuildVoice ? "voice" : "other";
  return {
    roles: guild.roles.cache
      .filter((r) => r.id !== guild.id)
      .map((r) => ({ id: r.id, name: r.name, color: r.color, hoist: r.hoist, mentionable: r.mentionable, managed: r.managed })),
    channels: guild.channels.cache.map((c) => ({
      id: c.id,
      name: c.name,
      kind: kindOf(c),
      parentId: c.parentId,
      topic: "topic" in c ? (c.topic ?? null) : null,
    })),
  };
}

/** Returns a problem to show the user, or null if the bot has what it needs. */
export function missingPowers(guild: Guild): string | null {
  const me = guild.members.me;
  if (!me) return "I can't see myself in this server. Try again in a minute.";
  if (me.permissions.has(PermissionFlagsBits.Administrator)) return null;
  const need = [PermissionFlagsBits.ManageRoles, PermissionFlagsBits.ManageChannels];
  return need.every((p) => me.permissions.has(p))
    ? null
    : "I need **Administrator** (or Manage Roles + Manage Channels). Server Settings → Roles → Veto bot role → turn it on, then run /setup again.";
}

export interface ApplyResult { plan: Plan; warnings: string[] }

export async function applyLayout(guild: Guild, store: StateStore, reason: string): Promise<ApplyResult> {
  await guild.roles.fetch();
  await guild.channels.fetch();
  const plan = makePlan(snapshot(guild), store.get());
  const warnings: string[] = [];
  const me = guild.members.me!;
  const myTop = me.roles.highest.position;

  // 1. Roles
  const roleIds: Record<string, string> = {};
  for (const [i, spec] of ROLES.entries()) {
    const step = plan.roles[i]!;
    const data = { name: spec.name, color: spec.color, hoist: spec.hoist, mentionable: spec.mentionable, reason };
    let role: Role | null = step.id ? guild.roles.cache.get(step.id) ?? null : null;
    if (!role) {
      role = await guild.roles.create({ ...data, permissions: [] });
    } else if (step.changes.length) {
      if (role.position >= myTop) {
        warnings.push(`Role **${role.name}** is above my role, so I left it. Drag the Veto bot role to the top of the list.`);
      } else {
        role = await role.edit(data);
      }
    }
    if (spec.perms && role.position < myTop) {
      const want = spec.perms.reduce((a, b) => a | b, 0n);
      if (role.permissions.bitfield !== want) {
        const r0 = role;
        role = await r0.setPermissions(want, reason).catch((e) => {
          warnings.push(`Couldn't set permissions on **${r0.name}** (${(e as Error).message}).`);
          return r0;
        });
      }
    }
    roleIds[spec.key] = role.id;
  }
  // Every bot account gets the Bots role so they list separately.
  const botMembers = await guild.members.fetch().then((m) => m.filter((x) => x.user.bot), () => null);
  for (const m of botMembers?.values() ?? []) {
    if (!m.roles.cache.has(roleIds.bots!)) await m.roles.add(roleIds.bots!, reason).catch(() => undefined);
  }
  // Order our roles directly under the bot's own role, top to bottom like layout.ts.
  const movable = ROLES.map((s) => guild.roles.cache.get(roleIds[s.key]!)).filter((r): r is Role => !!r && r.position < myTop);
  if (movable.length) {
    await guild.roles.setPositions(movable.map((r, i) => ({ role: r.id, position: Math.max(1, myTop - 1 - i) }))).catch((e) => {
      warnings.push(`Couldn't reorder roles (${(e as Error).message}). Drag them by hand if the order looks off.`);
    });
  }
  const booster = guild.roles.premiumSubscriberRole;
  if (booster && booster.color !== BOOSTER_COLOR && booster.position < myTop) {
    await booster.setColor(BOOSTER_COLOR, reason).catch(() => undefined);
  }

  const ids = { everyone: guild.id, member: roleIds.member!, staff: roleIds.staff!, linked: roleIds.linked!, bot: me.id };

  // 2. Categories and channels, in layout order
  const categoryIds: Record<string, string> = {};
  const channelIds: Partial<Record<ChannelKey, string>> = {};
  let channelIndex = 0;
  for (const [ci, category] of LAYOUT.entries()) {
    const step = plan.categories[ci]!;
    const overwrites = overwritesFor(category.access, ids);
    let cat = step.id ? guild.channels.cache.get(step.id) : undefined;
    if (!cat || cat.type !== ChannelType.GuildCategory) {
      cat = await guild.channels.create({ name: category.name, type: ChannelType.GuildCategory, permissionOverwrites: overwrites, reason });
    } else {
      await cat.edit({ name: category.name, permissionOverwrites: overwrites, reason });
    }
    await cat.setPosition(ci).catch(() => undefined);
    categoryIds[category.key] = cat.id;

    for (const [position, spec] of category.channels.entries()) {
      const chStep = plan.channels[channelIndex++]!;
      const rankIds = spec.ranks?.map((k) => roleIds[k]).filter((x): x is string => !!x);
      const permissionOverwrites = withExtra(overwritesFor(spec.access, ids, rankIds), spec.extra, roleIds);
      const type = spec.voice ? ChannelType.GuildVoice : ChannelType.GuildText;
      const existing = chStep.id ? guild.channels.cache.get(chStep.id) : undefined;
      const fields = { name: spec.name, parent: cat.id, permissionOverwrites, position, reason, ...(spec.voice ? {} : { topic: spec.topic ?? null }) };
      const channel = existing && !existing.isThread() && existing.type !== ChannelType.GuildCategory
        ? await existing.edit(fields as never)
        : await guild.channels.create({ ...fields, type } as never);
      channelIds[spec.key] = (channel as { id: string }).id;
    }
  }

  store.update((s) => {
    s.roles = { ...s.roles, ...roleIds };
    s.categories = { ...s.categories, ...categoryIds };
    s.channels = { ...s.channels, ...channelIds };
  });
  return { plan, warnings };
}
