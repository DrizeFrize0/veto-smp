/** Reads and checks the bot's settings from environment variables (.env). */

export interface Config {
  discordToken: string;
  clientId: string;
  guildId: string;
  bridgeChannelId: string;
  ticketCategoryId: string;
  staffRoleId: string;
  linkedRoleId: string | undefined;
  staffLogChannelId: string | undefined;
  vetocoreUrl: string;
  vetocoreToken: string;
  eventsPort: number;
}

const SNOWFLAKE = /^\d{17,20}$/;

export class ConfigError extends Error {}

export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  const problems: string[] = [];

  const required = (name: string): string => {
    const value = env[name]?.trim();
    if (!value) problems.push(`${name} is missing`);
    return value ?? "";
  };
  const id = (name: string): string => {
    const value = required(name);
    if (value && !SNOWFLAKE.test(value)) problems.push(`${name} must be a Discord ID (17-20 digits)`);
    return value;
  };
  const optionalId = (name: string): string | undefined => {
    const value = env[name]?.trim();
    if (!value) return undefined;
    if (!SNOWFLAKE.test(value)) problems.push(`${name} must be a Discord ID (17-20 digits)`);
    return value;
  };

  const config: Config = {
    discordToken: required("DISCORD_TOKEN"),
    clientId: id("DISCORD_CLIENT_ID"),
    guildId: id("DISCORD_GUILD_ID"),
    bridgeChannelId: id("BRIDGE_CHANNEL_ID"),
    ticketCategoryId: id("TICKET_CATEGORY_ID"),
    staffRoleId: id("STAFF_ROLE_ID"),
    linkedRoleId: optionalId("LINKED_ROLE_ID"),
    staffLogChannelId: optionalId("STAFF_LOG_CHANNEL_ID"),
    vetocoreUrl: (env.VETOCORE_URL?.trim() || "http://127.0.0.1:8765").replace(/\/+$/, ""),
    vetocoreToken: required("VETOCORE_TOKEN"),
    eventsPort: Number(env.EVENTS_PORT?.trim() || "3000"),
  };

  if (!Number.isInteger(config.eventsPort) || config.eventsPort < 1 || config.eventsPort > 65535) {
    problems.push("EVENTS_PORT must be a port number");
  }
  if (config.vetocoreToken && config.vetocoreToken.length < 32) {
    problems.push("VETOCORE_TOKEN looks too short. Copy api.token from plugins/VetoCore/config.yml");
  }
  if (problems.length > 0) {
    throw new ConfigError(`Bad .env:\n  - ${problems.join("\n  - ")}`);
  }
  return config;
}
