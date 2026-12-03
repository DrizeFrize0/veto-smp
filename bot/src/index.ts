import { Client, Events, GatewayIntentBits, MessageFlags, type Interaction } from "discord.js";
import { join } from "node:path";
import { handleLink, handleLinkModal, handleOnline, handleUnlink, onGameUnlink, showLinkModal } from "./commands/link.js";
import { registerCommands } from "./commands/register.js";
import { ConfigError, loadConfig } from "./config.js";
import type { Ctx } from "./context.js";
import { postTo } from "./context.js";
import { startEventsServer } from "./events-server.js";
import { handlePunish, PUNISH_ACTIONS } from "./features/moderation.js";
import { handleStats, handleTop } from "./features/stats.js";
import { startStatusLoop } from "./features/status.js";
import { handleVoteButton, onVoteEnd, onVoteStart, syncVote } from "./features/vote.js";
import { handleRoleButton, onMemberJoin } from "./features/welcome.js";
import { discordToGame, formatEvent, type ServerEvent } from "./format.js";
import { handleSetup } from "./setup/command.js";
import { StateStore } from "./setup/state.js";
import { closeTicket, createTicket, showTicketModal, type TicketKind } from "./tickets.js";
import { VetoCoreClient, VetoCoreError } from "./vetocore.js";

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
  s.categories.support ??= legacy.ticketCategory;
  s.roles.staff ??= legacy.staffRole;
  s.roles.linked ??= legacy.linkedRole;
});

const client = new Client({
  intents: [
    GatewayIntentBits.Guilds,
    GatewayIntentBits.GuildMembers, // welcome messages and auto roles; turn on Server Members Intent in the Developer Portal
    GatewayIntentBits.GuildMessages,
    GatewayIntentBits.MessageContent, // reads mc-chat for the bridge; turn on Message Content Intent too
  ],
});
const ctx: Ctx = { config, api: new VetoCoreClient(config.vetocoreUrl, config.vetocoreToken), store, client };

// ---- Minecraft -> Discord -------------------------------------------------

function strings(value: unknown): string[] {
  return Array.isArray(value) ? value.filter((v): v is string => typeof v === "string") : [];
}

async function onServerEvent(event: ServerEvent) {
  const d = event.data;
  switch (event.type) {
    case "unlink":
      if (typeof d.discordId === "string") await onGameUnlink(ctx, d.discordId);
      return;
    case "vote_start":
      await onVoteStart(ctx, strings(d.options));
      break; // also announced in mc-chat below
    case "vote_end":
      await onVoteEnd(ctx, strings(d.options), Array.isArray(d.tally) ? d.tally.map(Number) : [], String(d.winner ?? ""));
      break;
  }
  const line = formatEvent(event);
  if (line) await postTo(ctx, "mcChat", line); // nobody gets pinged from Minecraft chat, ever
}

// ---- Discord -> Minecraft -------------------------------------------------

client.on(Events.MessageCreate, async (message) => {
  if (message.channelId !== store.channel("mcChat") || message.author.bot || message.webhookId) return;
  const text = discordToGame(message.content, message.attachments.size);
  if (!text) return;
  const author = message.member?.displayName ?? message.author.username;
  try {
    await ctx.api.sendChat(author, text);
  } catch (error) {
    if (!(error instanceof VetoCoreError)) throw error;
    await message.react("⚠️").catch(() => undefined); // server offline: show it wasn't delivered
  }
});

client.on(Events.GuildMemberAdd, (member) => void onMemberJoin(ctx, member).catch((e) => console.warn("Welcome failed:", e)));

// ---- Slash commands, buttons and forms -----------------------------------

async function route(interaction: Interaction) {
  if (interaction.isChatInputCommand()) {
    const name = interaction.commandName;
    if ((PUNISH_ACTIONS as string[]).includes(name)) return handlePunish(ctx, interaction);
    switch (name) {
      case "link": return handleLink(ctx, interaction);
      case "unlink": return handleUnlink(ctx, interaction);
      case "online": return handleOnline(ctx, interaction);
      case "stats": return handleStats(ctx, interaction);
      case "top": return handleTop(ctx, interaction);
      case "close": return closeTicket(ctx, interaction);
      case "setup": return handleSetup(ctx, interaction);
    }
  } else if (interaction.isButton()) {
    const id = interaction.customId;
    if (id === "ticket:close") return closeTicket(ctx, interaction);
    if (id === "link:open") return showLinkModal(interaction);
    if (id === "link:unlink") return handleUnlink(ctx, interaction);
    const ticket = /^ticket:open:(help|appeal)$/.exec(id);
    if (ticket) return showTicketModal(interaction, ticket[1] as TicketKind);
    const vote = /^vote:([1-5])$/.exec(id);
    if (vote) return handleVoteButton(ctx, interaction, Number(vote[1]));
    const role = /^role:(\w+)$/.exec(id);
    if (role) return handleRoleButton(ctx, interaction, role[1]!);
  } else if (interaction.isModalSubmit()) {
    if (interaction.customId === "link:submit") return handleLinkModal(ctx, interaction);
    const submit = /^ticket:submit:(help|appeal)$/.exec(interaction.customId);
    if (submit) return createTicket(ctx, interaction, submit[1] as TicketKind);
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
  await startEventsServer(config.eventsPort, config.vetocoreToken, (event) => void onServerEvent(event).catch((e) => console.warn("Event failed:", e)));
  console.log(`Listening for VetoCore events on 127.0.0.1:${config.eventsPort}/events`);
  if (!store.channel("welcome")) console.log("Layout not built yet. Run /setup in Discord.");
  startStatusLoop(ctx);
  await syncVote(ctx);
});

for (const signal of ["SIGINT", "SIGTERM"] as const) {
  process.on(signal, () => {
    console.log("Shutting down");
    void client.destroy().finally(() => process.exit(0));
  });
}

await client.login(config.discordToken);
