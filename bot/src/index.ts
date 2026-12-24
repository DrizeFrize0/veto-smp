import { Client, Events, GatewayIntentBits, MessageFlags, Partials, type Interaction } from "discord.js";
import { Ai } from "./ai.js";
import { join } from "node:path";
import { handleLink, handleLinkModal, handleOnline, handleUnlink, onGameUnlink, showLinkModal } from "./commands/link.js";
import { registerCommands } from "./commands/register.js";
import { ConfigError, loadConfig } from "./config.js";
import type { Ctx } from "./context.js";
import { alertEmbed, parseAntiCheat, punishEmbed } from "./features/anticheat.js";
import { postTo } from "./context.js";
import { startEventsServer } from "./events-server.js";
import { handleReviewButton, onEditForAutomod, onMessageForAutomod } from "./features/automod.js";
import { handleChangelogCommand, handleShareButton, handleShareModal, startChangelogLoop } from "./features/changelog.js";
import { onMemberLog, onMessageDelete, onMessageUpdate } from "./features/logs.js";
import { handlePunish } from "./features/moderation.js";
import { handleAnnounceModal, handleStaffCommand, STAFF_COMMANDS } from "./features/staff.js";
import { handleSocialsCommand } from "./features/about.js";
import { handleStaffRankCommand } from "./features/staffranks.js";
import { startTempbanSweeper } from "./features/discordmod.js";
import { EVERYONE_COMMANDS, handleEveryoneCommand } from "./features/everyone.js";
import { handleEnter, startGiveawaySweeper } from "./features/giveaways.js";
import { onMessageForXp } from "./features/levels.js";
import { onMessageForAfk } from "./features/utility.js";
import { onPrefixMessage } from "./prefix.js";
import { handleVerifyButton } from "./features/verify.js";
import { onSuggestion } from "./features/suggestions.js";
import { handleStats, handleTop } from "./features/stats.js";
import { gameLine, postGameEvent } from "./features/mcchat.js";
import { startPictures } from "./features/pictures.js";
import { startStatusLoop } from "./features/status.js";
import { currentInvite } from "./features/invite.js";
import { siteFeed, startWebsiteSync } from "./features/website.js";
import { handleIdeaModeration, handleTownButton, handleTownModal, handleTownSelect, onTownEvent, startTownLoop } from "./features/town.js";
import { handleRoleButton, onMemberJoin, onMemberLeave } from "./features/welcome.js";
import { COLORS, brandEmbed } from "./brand.js";
import { formatEventReminder, formatGuard, formatVoteMonth, formatWarn, type ServerEvent } from "./format.js";
import { rejectLongWaits, setupRunning } from "./setup/apply.js";
import { handleCleanup, handleCleanupButton } from "./setup/cleanup.js";
import { handleSetup } from "./setup/command.js";
import { publishPanel } from "./setup/panels.js";
import { StateStore } from "./setup/state.js";
import { claimTicket, closeTicket, createTicket, handleTicketCommand, showTicketModal, startTicketSweeper, type TicketKind } from "./tickets.js";
import { mayUse } from "./permissions.js";
import { VetoCoreClient, VetoCoreError } from "./vetocore.js";
import { handleGuideSelect } from "./features/guide.js";
import { handleAppButton, handleApplicationsCommand, showApplyModal, submitApplication } from "./features/applications.js";
import { onCountingMessage } from "./features/counting.js";
import { onGameRank, onMemberRolesChanged, onStaffLeft } from "./features/ranksync.js";
import { handleGameTop, handleGameXp, handleTriviaButton, handleTriviaCommand, startDailyTrivia } from "./features/trivia.js";

const config = (() => {
  try {
    return loadConfig();
  } catch (error) {
    if (error instanceof ConfigError) {
      console.error(error.message);
      process.exit(1);
    }
    throw error;
  }
})();

const store = new StateStore(join(config.dataDir, "state.json"));
// v0.1 used IDs in .env. Adopt them so /setup reuses those channels and roles instead of making copies.
store.update((s) => {
  const legacy = config.legacyIds;
  s.channels.mcChat ??= legacy.bridgeChannel;
  s.channels.staffLog ??= legacy.staffLogChannel;
  s.categories.tickets ??= legacy.ticketCategory;
  s.roles.staff ??= legacy.staffRole;
  s.roles.linked ??= legacy.linkedRole;
});

const client = new Client({
  rest: { rejectOnRateLimit: rejectLongWaits }, // only does anything while /setup runs
  intents: [
    GatewayIntentBits.Guilds,
    GatewayIntentBits.GuildMembers, // welcome messages and auto roles; turn on Server Members Intent in the Developer Portal
    GatewayIntentBits.GuildMessages,
    GatewayIntentBits.GuildInvites, // notices when the website's invite is deleted, so a new one is made right away
    GatewayIntentBits.MessageContent, // reads messages for the bridge and automod; turn on Message Content Intent too
  ],
  partials: [Partials.GuildMember], // so "left" logs work for members who weren't cached
});
const ai = new Ai({ apiKey: config.anthropicApiKey, dailyLimit: config.aiDailyLimit });
const ctx: Ctx = { config, api: new VetoCoreClient(config.vetocoreUrl, config.vetocoreToken), store, client, ai };

// ---- Minecraft -> Discord -------------------------------------------------

function strings(value: unknown): string[] {
  return Array.isArray(value) ? value.filter((v): v is string => typeof v === "string") : [];
}

async function onServerEvent(event: ServerEvent) {
  const d = event.data;
  siteFeed.record(event.type, d); // public events only; feedEntry() ignores chat, staff and anticheat events
  switch (event.type) {
    case "unlink":
      if (typeof d.discordId === "string") await onGameUnlink(ctx, d.discordId, typeof d.uuid === "string" ? d.uuid : undefined, typeof d.name === "string" ? d.name : undefined);
      return;
    case "guard": {
      const line = formatGuard(event);
      if (line) await postTo(ctx, "staffLog", line);
      return; // never in public chat
    }
    case "warn": {
      const line = formatWarn(event);
      if (line) await postTo(ctx, "modLog", line);
      return;
    }
    case "event": {
      const line = formatEventReminder(event);
      if (!line) return;
      const role = ctx.store.role("pingEvents");
      await postTo(ctx, "events", {
        content: role ? `<@&${role}>` : undefined,
        embeds: [brandEmbed(COLORS.gold).setDescription(line)],
        allowedMentions: { parse: [], roles: role ? [role] : [] },
      });
      return;
    }
    case "anticheat_alert":
    case "anticheat_punish": {
      const data = parseAntiCheat(d);
      if (!data) return;
      const embed = event.type === "anticheat_punish" ? punishEmbed(data) : alertEmbed(data);
      await postTo(ctx, "anticheat", { embeds: [embed] });
      return;
    }
    case "end_open":
      await postTo(ctx, "announcements", {
        content: "@everyone 🐉 **The End is now open!** Get to a stronghold, the dragon is waiting.",
        allowedMentions: { parse: ["everyone"] },
      });
      break; // also shown in mc-chat below
    case "vote_month": {
      const line = formatVoteMonth(event);
      if (line) await postTo(ctx, "announcements", { embeds: [brandEmbed(COLORS.gold).setDescription(line)], allowedMentions: { parse: [] } });
      return;
    }
    case "rank":
      if (typeof d.uuid === "string" && typeof d.rank === "string") await onGameRank(ctx, d.uuid, d.rank);
      return;
  }
  if (event.type.startsWith("town_")) {
    await onTownEvent(ctx, event.type, d); // the game shows its own lines in chat, so nothing in mc-chat
    return;
  }
  await postGameEvent(ctx, event);
}

// ---- Discord -> Minecraft -------------------------------------------------

client.on(Events.MessageCreate, (message) => {
  void onCountingMessage(ctx, message).catch((e) => console.warn("Counting failed:", e));
  void onMessageForAutomod(ctx, message).catch((e) => console.warn("Automod failed:", e));
  void onSuggestion(ctx, message).catch((e) => console.warn("Suggestion failed:", e));
  void onPrefixMessage(ctx, message).catch((e) => console.warn("Prefix command failed:", e));
  void onMessageForXp(ctx, message).catch((e) => console.warn("XP failed:", e));
  void onMessageForAfk(ctx, message).catch((e) => console.warn("AFK failed:", e));
  void bridgeToGame(message).catch((e) => console.warn("Bridge failed:", e));
});

async function bridgeToGame(message: import("discord.js").Message) {
  if (message.channelId !== store.channel("mcChat") || message.author.bot || message.webhookId) return;
  if (!message.inGuild()) return;
  const line = await gameLine(ctx, message);
  if (!line) return;
  try {
    await ctx.api.sendChat(line);
  } catch (error) {
    if (!(error instanceof VetoCoreError)) throw error;
    await message.react("⚠️").catch(() => undefined); // server offline: show it wasn't delivered
  }
}

client.on(Events.GuildMemberUpdate, (oldMember, newMember) => {
  void onMemberRolesChanged(ctx, oldMember, newMember).catch((e) => console.warn("Rank sync failed:", e));
});

client.on(Events.GuildMemberAdd, (member) => {
  if (member.user.bot) {
    const bots = ctx.store.role("bots");
    if (bots) void member.roles.add(bots, "Bot account").catch(() => undefined);
  } else {
    void onMemberJoin(ctx, member).catch((e) => console.warn("Welcome failed:", e));
  }
  void onMemberLog(ctx, member, true).catch(() => undefined);
});
client.on(Events.GuildMemberRemove, (member) => {
  void onMemberLog(ctx, member, false).catch(() => undefined);
  void onMemberLeave(ctx, member).catch(() => undefined);
  void onStaffLeft(ctx, member).catch((e) => console.warn("Rank removal failed:", e));
});
client.on(Events.InviteDelete, (invite) => {
  if (invite.code === store.get().invite?.code) void currentInvite(ctx, true).catch(() => undefined);
});
client.on(Events.MessageDelete, (message) => void onMessageDelete(ctx, message).catch(() => undefined));
client.on(Events.MessageUpdate, (before, after) => {
  void onMessageUpdate(ctx, before, after).catch(() => undefined);
  void onEditForAutomod(ctx, before, after).catch((e) => console.warn("Automod (edit) failed:", e));
});

// ---- Slash commands, buttons and forms -----------------------------------

async function route(interaction: Interaction) {
  if (interaction.guildId !== config.guildId) return; // only our own server, even if someone adds the bot elsewhere
  if (interaction.isChatInputCommand()) {
    const name = interaction.commandName;
    // Discord hides staff commands already; this is the bot's own lock behind that.
    if (interaction.inCachedGuild() && !mayUse(interaction.member, name)) {
      return interaction.reply({ content: "Your rank can't use that one.", flags: MessageFlags.Ephemeral });
    }
    if (name === "mc") return handlePunish(ctx, interaction);
    if (EVERYONE_COMMANDS.includes(name)) return handleEveryoneCommand(ctx, interaction);
    if (STAFF_COMMANDS.includes(name)) return handleStaffCommand(ctx, interaction);
    switch (name) {
      case "link": return handleLink(ctx, interaction);
      case "unlink": return handleUnlink(ctx, interaction);
      case "online": return handleOnline(ctx, interaction);
      case "stats": return handleStats(ctx, interaction);
      case "top": return handleTop(ctx, interaction);
      case "close": return closeTicket(ctx, interaction);
      case "setup": return handleSetup(ctx, interaction);
      case "socials": return handleSocialsCommand(ctx, interaction);
      case "staff": return handleStaffRankCommand(ctx, interaction);
      case "cleanup": return handleCleanup(ctx, interaction);
      case "ticket": return handleTicketCommand(ctx, interaction);
      case "changelog": return handleChangelogCommand(ctx, interaction);
      case "trivia": return handleTriviaCommand(ctx, interaction);
      case "gametop": return handleGameTop(ctx, interaction);
      case "gamexp": return handleGameXp(ctx, interaction);
      case "applications": return handleApplicationsCommand(ctx, interaction);
    }
  } else if (interaction.isButton()) {
    const id = interaction.customId;
    if (id === "ticket:close") return closeTicket(ctx, interaction);
    if (id === "ticket:claim") return claimTicket(ctx, interaction);
    if (id === "giveaway:enter") return handleEnter(ctx, interaction);
    if (id === "verify:start") return handleVerifyButton(ctx, interaction, "start");
    const verifyPick = /^verify:pick:(\d+)$/.exec(id);
    if (verifyPick) return handleVerifyButton(ctx, interaction, "pick", Number(verifyPick[1]));
    const cleanup = /^cleanup:(archive|delete|delete-confirm)$/.exec(id);
    if (cleanup) return handleCleanupButton(ctx, interaction, cleanup[1]!);
    const review = /^mod:(delete|timeout|ok):(\d+):(\d+):(\d+)$/.exec(id);
    if (review) return handleReviewButton(ctx, interaction, review[1]!, review[2]!, review[3]!, review[4]!);
    if (id === "changelog:share") return handleShareButton(ctx, interaction);
    if (id === "link:open") return showLinkModal(interaction);
    const apply = /^apply:(helper|builder|dev)$/.exec(id);
    if (apply) return showApplyModal(ctx, interaction, apply[1]!);
    const app = /^app:(interview|accept|deny|end):(\d+)$/.exec(id);
    if (app) return handleAppButton(ctx, interaction, app[1]!, app[2]!);
    const trivia = /^trivia:([0-3])$/.exec(id);
    if (trivia) return handleTriviaButton(ctx, interaction, Number(trivia[1]));
    if (id === "link:unlink") return handleUnlink(ctx, interaction);
    const ticket = /^ticket:open:(help|report|bug|appeal)$/.exec(id);
    if (ticket) return showTicketModal(interaction, ticket[1] as TicketKind);
    const town = /^town:(run|sign|vote|veto|suggest|ideas|recall|recall-yes|recall-no)$/.exec(id);
    if (town) return handleTownButton(ctx, interaction, town[1]!);
    const townMod = /^townmod:(good|bad|reject):(\d+)$/.exec(id);
    if (townMod) return handleIdeaModeration(ctx, interaction, townMod[1]!, Number(townMod[2]));
    const role = /^role:(\w+)$/.exec(id);
    if (role) return handleRoleButton(ctx, interaction, role[1]!);
  } else if (interaction.isStringSelectMenu()) {
    if (interaction.customId === "guide:page") return handleGuideSelect(ctx, interaction);
    const townSel = /^townsel:(sign|vote|veto|idea)$/.exec(interaction.customId);
    if (townSel) return handleTownSelect(ctx, interaction, townSel[1]!);
  } else if (interaction.isModalSubmit()) {
    if (interaction.customId === "changelog:submit") return handleShareModal(ctx, interaction);
    if (interaction.customId === "link:submit") return handleLinkModal(ctx, interaction);
    const townModal = /^townmodal:(run|suggest)$/.exec(interaction.customId);
    if (townModal) return handleTownModal(ctx, interaction, townModal[1]!);
    const announce = /^announce:(\w+)$/.exec(interaction.customId);
    if (announce) return handleAnnounceModal(ctx, interaction, announce[1]!);
    const submit = /^ticket:submit:(help|report|bug|appeal)$/.exec(interaction.customId);
    if (submit) return createTicket(ctx, interaction, submit[1] as TicketKind);
    const applySubmit = /^apply:submit:(helper|builder|dev)$/.exec(interaction.customId);
    if (applySubmit) return submitApplication(ctx, interaction, applySubmit[1]!);
  }
}

client.on(Events.InteractionCreate, async (interaction) => {
  try {
    await route(interaction);
  } catch (error) {
    console.error("Interaction failed:", error);
    if (interaction.isRepliable()) {
      const reply = { content: "Something went wrong. Staff have been told.", flags: MessageFlags.Ephemeral } as const;
      await (interaction.deferred || interaction.replied ? interaction.followUp(reply) : interaction.reply(reply)).catch(() => undefined);
    }
  }
});

// ---- Start ----------------------------------------------------------------

client.once(Events.ClientReady, async (ready) => {
  console.log(`Logged in as ${ready.user.tag}`);
  await registerCommands(config.discordToken, config.clientId, config.guildId)
    .then(() => console.log("Slash commands registered"))
    .catch((e) => console.error("Could not register slash commands:", e));
  // Know every member and their roles from the start. Without this, a demotion or a kick right after a restart
  // looks like "unknown before" and their rank in game would stay.
  await ready.guilds.cache.get(config.guildId)?.members.fetch().catch((e) => console.warn("Could not load the member list:", (e as Error).message));
  // If the events port is taken (e.g. an old bot still running), keep the Discord side working and say why.
  await startEventsServer(config.eventsPort, config.vetocoreToken, (event) => void onServerEvent(event).catch((e) => console.warn("Event failed:", e)))
    .then(() => console.log(`Listening for VetoCore events on 127.0.0.1:${config.eventsPort}/events`))
    .catch((e) => console.error(`Could not listen on 127.0.0.1:${config.eventsPort} (${(e as Error).message}). Game chat/joins won't reach Discord until the bot restarts with the port free.`));
  ready.rest.on("rateLimited", (limit) => {
    if (setupRunning() && limit.retryAfter > 5_000) console.log(`/setup: Discord rate limit, ${Math.ceil(limit.retryAfter / 1000)}s on ${limit.method} ${limit.route}`);
  });
  void startPictures(config); // in the background: the first download takes a minute
  if (!store.channel("welcome")) console.log("Layout not built yet. Run /setup in Discord.");
  // One loop failing to start must not stop the others.
  // The about-us text can change with a bot update: refresh it here so that doesn't need another /setup.
  if (store.channel("about")) await publishPanel(ctx, "about").catch((e) => console.warn("Could not refresh about-us:", (e as Error).message));
  const loops: [string, (c: typeof ctx) => unknown][] = [
    ["status", startStatusLoop],
    ["website sync", startWebsiteSync],
    ["ticket sweeper", startTicketSweeper],
    ["changelog", startChangelogLoop],
    ["tempban sweeper", startTempbanSweeper],
    ["giveaways", startGiveawaySweeper],
    ["daily trivia", startDailyTrivia],
    ["town hall", startTownLoop],
  ];
  for (const [name, start] of loops) {
    try {
      start(ctx);
    } catch (e) {
      console.error(`Could not start the ${name} loop:`, e);
    }
  }
  console.log(ai.enabled ? `AI moderation on (max ${config.aiDailyLimit} calls a day)` : "AI off (no ANTHROPIC_API_KEY in .env)");
});

// Keep the bot up through Discord hiccups: log them instead of crashing.
client.on(Events.Error, (error) => console.error("Discord client error:", error));
client.on(Events.Warn, (message) => console.warn("Discord warning:", message));
process.on("unhandledRejection", (reason) => console.error("Unhandled promise rejection:", reason));
process.on("uncaughtException", (error) => {
  // State may be broken now: save XP, then exit so Docker restarts a clean bot.
  console.error("Uncaught exception, restarting:", error);
  try {
    store.flush();
  } finally {
    process.exit(1);
  }
});

for (const signal of ["SIGINT", "SIGTERM"] as const) {
  process.on(signal, () => {
    console.log("Shutting down");
    store.flush(); // save XP that hasn't been written yet
    void client.destroy().finally(() => process.exit(0));
  });
}

await client.login(config.discordToken);
