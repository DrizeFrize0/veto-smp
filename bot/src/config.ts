/** Reads and checks the bot's settings from environment variables (.env). */

export interface Config {
  discordToken: string;
  clientId: string;
  guildId: string;
  vetocoreUrl: string;
  vetocoreToken: string;
  eventsPort: number;
  /** Where state.json (channel and role IDs from /setup) is kept. Mounted as a Docker volume. */
  dataDir: string;
  /** The rules posted in #rules. Docker mounts docs/rules.md here. */
  rulesFile: string;
  /** The guide posted in #guide. Docker mounts infra/server/essentials/info.txt here (same file as in-game /info). */
  guideFile: string;
  /** Claude API key for smart moderation, ticket summaries and changelogs. Optional: empty = AI off. */
  anthropicApiKey: string | undefined;
  /** Max Claude calls per day (UTC). Protects the bill from raids and bugs. */
  aiDailyLimit: number;
  /** GitHub repo whose merged pull requests become changelog posts. Empty = off. */
  changelogRepo: string | undefined;
  githubToken: string | undefined;
  /** Website live data: where the bot sends its snapshot (vetosmp.net/api/live). Empty token = off. */
  sitePushUrl: string;
  sitePushToken: string | undefined;
  /** Our own invite code, so automod doesn't delete links to our server. */
  inviteCode: string;
  /**
   * Old manual IDs from v0.1. Optional: /setup finds or makes everything now.
   * If set, /setup adopts these channels and roles instead of making new ones.
   */
  legacyIds: {
    bridgeChannel?: string;
    ticketCategory?: string;
    staffRole?: string;
    linkedRole?: string;
    staffLogChannel?: string;
  };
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
    vetocoreUrl: (env.VETOCORE_URL?.trim() || "http://127.0.0.1:8765").replace(/\/+$/, ""),
    vetocoreToken: required("VETOCORE_TOKEN"),
    eventsPort: Number(env.EVENTS_PORT?.trim() || "3000"),
    dataDir: env.DATA_DIR?.trim() || "data",
    rulesFile: env.RULES_FILE?.trim() || "content/rules.md",
    guideFile: env.GUIDE_FILE?.trim() || "content/guide.txt",
    anthropicApiKey: env.ANTHROPIC_API_KEY?.trim() || undefined,
    aiDailyLimit: Number(env.AI_DAILY_LIMIT?.trim() || "1000"),
    changelogRepo: env.CHANGELOG_REPO === undefined ? "DrizeFrize0/veto-smp" : env.CHANGELOG_REPO.trim() || undefined,
    githubToken: env.GITHUB_TOKEN?.trim() || undefined,
    sitePushUrl: env.SITE_PUSH_URL?.trim() || "https://vetosmp.net/api/live",
    sitePushToken: env.SITE_PUSH_TOKEN?.trim() || undefined,
    inviteCode: env.INVITE_CODE?.trim() || "Hdzr5E5dHb",
    legacyIds: {
      bridgeChannel: optionalId("BRIDGE_CHANNEL_ID"),
      ticketCategory: optionalId("TICKET_CATEGORY_ID"),
      staffRole: optionalId("STAFF_ROLE_ID"),
      linkedRole: optionalId("LINKED_ROLE_ID"),
      staffLogChannel: optionalId("STAFF_LOG_CHANNEL_ID"),
    },
  };

  if (!Number.isInteger(config.eventsPort) || config.eventsPort < 1 || config.eventsPort > 65535) {
    problems.push("EVENTS_PORT must be a port number");
  }
  if (!Number.isInteger(config.aiDailyLimit) || config.aiDailyLimit < 0) {
    problems.push("AI_DAILY_LIMIT must be a whole number (0 turns AI off)");
  }
  if (config.anthropicApiKey && !config.anthropicApiKey.startsWith("sk-ant-")) {
    problems.push("ANTHROPIC_API_KEY should start with sk-ant-. Copy it again from console.anthropic.com");
  }
  if (config.changelogRepo && !/^[\w.-]+\/[\w.-]+$/.test(config.changelogRepo)) {
    problems.push("CHANGELOG_REPO must look like owner/repo");
  }
  if (config.vetocoreToken && config.vetocoreToken.length < 32) {
    problems.push("VETOCORE_TOKEN looks too short. Copy api.token from plugins/VetoCore/config.yml");
  }
  if (config.sitePushToken && config.sitePushToken.length < 32) {
    problems.push("SITE_PUSH_TOKEN looks too short. Make one with: openssl rand -hex 32");
  }
  if (config.sitePushToken && !/^https:\/\//.test(config.sitePushUrl)) {
    problems.push("SITE_PUSH_URL must start with https://");
  }
  if (problems.length > 0) {
    throw new ConfigError(`Bad .env:\n  - ${problems.join("\n  - ")}`);
  }
  return config;
}
