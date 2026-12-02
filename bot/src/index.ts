import { ActivityType, Client, Events, GatewayIntentBits, MessageFlags, type Interaction } from "discord.js";
import { ConfigError, loadConfig } from "./config.js";
import { startEventsServer } from "./events-server.js";
import { discordToGame, formatEvent, type ServerEvent } from "./format.js";
import { handleLink, handleOnline, handleUnlink } from "./commands/link.js";
import { closeTicket, createTicket, postPanel, showTicketModal, type TicketKind } from "./tickets.js";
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

const api = new VetoCoreClient(config.vetocoreUrl, config.vetocoreToken);
const client = new Client({
  intents: [
    GatewayIntentBits.Guilds,
    GatewayIntentBits.GuildMessages,
    GatewayIntentBits.MessageContent, // needed to read bridge messages; turn it on in the Developer Portal
  ],
});

// ---- Minecraft -> Discord -------------------------------------------------

async function onServerEvent(event: ServerEvent) {
  if (event.type === "unlink" && config.linkedRoleId && typeof event.data.discordId === "string") {
    const guild = client.guilds.cache.get(config.guildId);
    const member = await guild?.members.fetch(event.data.discordId).catch(() => null);
    await member?.roles.remove(config.linkedRoleId, "Unlinked in game").catch(() => undefined);
    return;
  }
  const line = formatEvent(event);
  if (!line) return;
  const channel = client.channels.cache.get(config.bridgeChannelId);
  if (channel?.isSendable()) {
    // allowedMentions: nobody gets pinged from Minecraft chat, ever.
    await channel.send({ content: line, allowedMentions: { parse: [] } }).catch((e) => console.warn("Bridge send failed:", e));
  }
}

// ---- Discord -> Minecraft -------------------------------------------------

client.on(Events.MessageCreate, async (message) => {
  if (message.channelId !== config.bridgeChannelId || message.author.bot || message.webhookId) return;
  const text = discordToGame(message.content, message.attachments.size);
  if (!text) return;
  const author = message.member?.displayName ?? message.author.username;
  try {
    await api.sendChat(author, text);
  } catch (error) {
    if (!(error instanceof VetoCoreError)) throw error;
    await message.react("⚠️").catch(() => undefined); // server offline: show it wasn't delivered
  }
});

// ---- Slash commands, buttons and forms -----------------------------------

async function route(interaction: Interaction) {
  if (interaction.isChatInputCommand()) {
    switch (interaction.commandName) {
      case "link": return handleLink(interaction, config, api);
      case "unlink": return handleUnlink(interaction, config, api);
      case "online": return handleOnline(interaction, api);
      case "ticket-panel": return postPanel(interaction);
      case "close": return closeTicket(interaction, config);
    }
  } else if (interaction.isButton()) {
    if (interaction.customId === "ticket:close") return closeTicket(interaction, config);
    const open = /^ticket:open:(help|appeal)$/.exec(interaction.customId);
    if (open) return showTicketModal(interaction, open[1] as TicketKind);
  } else if (interaction.isModalSubmit()) {
    const submit = /^ticket:submit:(help|appeal)$/.exec(interaction.customId);
    if (submit) return createTicket(interaction, submit[1] as TicketKind, config, api);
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

// ---- Status: "Playing 3/50 on Veto SMP" ----------------------------------

async function updateStatus() {
  try {
    const { online, max } = await api.players();
    client.user?.setActivity(`${online}/${max} on Veto SMP`, { type: ActivityType.Playing });
  } catch {
    client.user?.setActivity("Server offline", { type: ActivityType.Watching });
  }
}

client.once(Events.ClientReady, async (ready) => {
  console.log(`Logged in as ${ready.user.tag}`);
  await startEventsServer(config.eventsPort, config.vetocoreToken, (event) => void onServerEvent(event));
  console.log(`Listening for VetoCore events on 127.0.0.1:${config.eventsPort}/events`);
  await updateStatus();
  setInterval(() => void updateStatus(), 60_000);
});

for (const signal of ["SIGINT", "SIGTERM"] as const) {
  process.on(signal, () => {
    console.log("Shutting down");
    void client.destroy().finally(() => process.exit(0));
  });
}

await client.login(config.discordToken);
