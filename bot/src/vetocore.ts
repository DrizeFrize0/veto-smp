/** Client for the VetoCore plugin's local HTTP API. See core/README.md for the endpoints. */

export interface Link {
  uuid: string;
  name: string;
  discordId: string;
  linkedAt: number;
}

export interface OnlinePlayers {
  online: number;
  max: number;
  players: { name: string; uuid: string }[];
}

export type ConfirmResult =
  | { ok: true; link: Link }
  | { ok: false; reason: "invalid_code" | "discord_taken" };

export type StatKey = "playtime" | "deaths" | "kills" | "pvp" | "mined" | "walked";
export const STAT_KEYS: StatKey[] = ["playtime", "deaths", "kills", "pvp", "mined", "walked"];

export interface PlayerProfile {
  name: string;
  uuid: string;
  founder: boolean;
  /** Playtime ranks reached in game (settler, explorer, veteran, legend). Missing on VetoCore < 0.8. */
  ranks?: string[];
  stats: Record<StatKey, number>;
}

export interface TopList {
  stat: StatKey;
  entries: { name: string; uuid: string; value: number }[];
}

export type PunishAction = "warn" | "kick" | "tempban" | "ban" | "unban";

export interface PunishRequest {
  action: PunishAction;
  player: string;
  duration?: string;
  reason?: string;
  staff: string;
}

export type PunishResult = { ok: true; command: string } | { ok: false; error: string };

/** The mayor system (VetoCore GET /api/town, 0.11+). Every field may be missing on older VetoCore versions. */
export interface TownRule {
  id?: string;
  name: string;
  description?: string;
  kind?: "good" | "bad";
  /** upcoming (48h veto window), active, vetoed */
  status?: string;
  announcedAt?: number;
  liveAt?: number;
  suggestedBy?: string;
  votes?: number;
}

export interface TownIdea {
  id: number;
  name: string;
  description?: string;
  by?: string;
  kind?: "good" | "bad";
  votes?: number;
  status?: string;
}

export interface TownState {
  month?: string;
  mayor?: { name: string; uuid?: string; since?: number; termsInRow?: number; vetoesLeft?: number; vetoesMax?: number; taxPercent?: number } | null;
  election?: {
    phase?: "none" | "signatures" | "campaign" | "voting";
    endsAt?: number;
    signaturesNeeded?: number;
    totalVotes?: number;
    candidates?: { name: string; uuid?: string; signatures?: number; qualified?: boolean; votes?: number; slogan?: string }[];
  };
  recall?: { active?: boolean; phase?: "petition" | "voting"; signatures?: number; needed?: number; yes?: number; no?: number; yesPercent?: number; endsAt?: number };
  rules?: TownRule[];
  suggestions?: TownIdea[];
  /** Only with town(true): ideas waiting for staff. */
  pending?: TownIdea[];
}

export type TownAction =
  | { action: "run"; slogan: string }
  | { action: "withdraw" }
  | { action: "sign" | "vote"; candidate: string }
  | { action: "rally"; message: string }
  | { action: "veto"; rule: string }
  | { action: "recall-sign" }
  | { action: "recall-vote"; yes: boolean }
  | { action: "suggest"; name: string; description: string }
  | { action: "suggestion-vote"; id: number }
  | { action: "tax"; percent: number };

/** ok: the game's own message for the player. not_linked: no linked account. rejected: the game said no (message says why). */
export type TownResult = { ok: true; message: string } | { ok: false; reason: "not_linked" | "rejected" | "off"; message: string };

/** A Discord message on its way into the game. Everything after `message` is optional (VetoCore before 0.23 ignores it). */
export interface DiscordLine {
  author: string;
  message: string;
  discordId?: string;
  role?: string;
  /** "#rrggbb" */
  color?: string;
  replyTo?: string;
  /** Label in the message, like "[image]" -> the file's address. */
  files?: Record<string, string>;
}

/** Thrown when the Minecraft server is offline or answers with something unexpected. */
export class VetoCoreError extends Error {}

export class VetoCoreClient {
  constructor(
    private readonly baseUrl: string,
    private readonly token: string,
    private readonly fetchImpl: typeof fetch = fetch,
  ) {}

  async players(): Promise<OnlinePlayers> {
    const res = await this.request("GET", "/api/players");
    return this.json<OnlinePlayers>(res, [200]);
  }

  async findByDiscord(discordId: string): Promise<Link | null> {
    const res = await this.request("GET", `/api/link?discordId=${encodeURIComponent(discordId)}`);
    if (res.status === 404) return null;
    return this.json<Link>(res, [200]);
  }

  async findByUuid(uuid: string): Promise<Link | null> {
    const res = await this.request("GET", `/api/link?uuid=${encodeURIComponent(uuid)}`);
    if (res.status === 404) return null;
    return this.json<Link>(res, [200]);
  }

  async confirmLink(code: string, discordId: string): Promise<ConfirmResult> {
    const res = await this.request("POST", "/api/link", { code, discordId });
    if (res.status === 404) return { ok: false, reason: "invalid_code" };
    if (res.status === 409) return { ok: false, reason: "discord_taken" };
    return { ok: true, link: await this.json<Link>(res, [200]) };
  }

  async unlink(discordId: string): Promise<Link | null> {
    const res = await this.request("DELETE", `/api/link?discordId=${encodeURIComponent(discordId)}`);
    if (res.status === 404) return null;
    return this.json<Link>(res, [200]);
  }

  async sendChat(line: DiscordLine): Promise<void> {
    const res = await this.request("POST", "/api/chat", { ...line });
    if (res.status !== 204) throw new VetoCoreError(`chat failed: HTTP ${res.status}`);
  }

  /** Looks a player up by Minecraft name, UUID or linked Discord ID. Null if unknown or not linked. */
  async stats(by: { name: string } | { uuid: string } | { discordId: string }): Promise<PlayerProfile | null> {
    const [key, value] = Object.entries(by)[0]!;
    const res = await this.request("GET", `/api/stats?${key}=${encodeURIComponent(value)}`);
    if (res.status === 404) return null;
    return this.json<PlayerProfile>(res, [200]);
  }

  async top(stat: StatKey, limit = 10): Promise<TopList> {
    const res = await this.request("GET", `/api/top?stat=${stat}&limit=${limit}`);
    return this.json<TopList>(res, [200]);
  }

  /** The mayor, election, recall and this month's rules. Null if this VetoCore has no mayor system yet. */
  async town(withPending = false): Promise<TownState | null> {
    const res = await this.request("GET", withPending ? "/api/town?pending=1" : "/api/town");
    if (res.status === 404) return null;
    return this.json<TownState>(res, [200]);
  }

  /** A player's town action from Discord. VetoCore checks every rule, so its message can go straight to the player. */
  async townAction(discordId: string, action: TownAction): Promise<TownResult> {
    return this.townPost({ discordId, ...action });
  }

  /** Staff approving or rejecting a rule idea. The bot checks the staff role before calling this. */
  async moderateIdea(id: number, approve: boolean, kind: "good" | "bad", staff: string): Promise<TownResult> {
    return this.townPost({ action: "moderate", id, approve, kind, staff });
  }

  private async townPost(body: Record<string, unknown>): Promise<TownResult> {
    const res = await this.request("POST", "/api/town", body);
    if (res.status === 404) {
      const error = await res.json().catch(() => ({})) as { error?: string };
      return error.error === "town_off"
        ? { ok: false, reason: "off", message: "The mayor system is turned off on the server." }
        : { ok: false, reason: "not_linked", message: "Link your Minecraft account first (link-account channel)." };
    }
    const json = await this.json<{ ok?: boolean; message?: string }>(res, [200, 409]);
    return res.status === 200 ? { ok: true, message: json.message ?? "Done." } : { ok: false, reason: "rejected", message: json.message ?? "Not allowed." };
  }

  async punish(request: PunishRequest): Promise<PunishResult> {
    const res = await this.request("POST", "/api/punish", request);
    if (res.status === 400 || res.status === 502) {
      const body = (await res.json().catch(() => ({}))) as { error?: string };
      return { ok: false, error: body.error ?? "command_failed" };
    }
    return { ok: true, ...(await this.json<{ command: string }>(res, [200])) };
  }

  /** Mirrors a Discord staff role to the LuckPerms group in game. */
  async setRank(uuid: string, group: string, add: boolean): Promise<PunishResult> {
    const res = await this.request("POST", "/api/rank", { uuid, group, add });
    if (res.status === 400 || res.status === 502) {
      const body = (await res.json().catch(() => ({}))) as { error?: string };
      return { ok: false, error: body.error ?? "command_failed" };
    }
    return { ok: true, ...(await this.json<{ command: string }>(res, [200])) };
  }

  private async request(method: string, path: string, body?: unknown): Promise<Response> {
    try {
      return await this.fetchImpl(this.baseUrl + path, {
        method,
        headers: {
          Authorization: `Bearer ${this.token}`,
          ...(body === undefined ? {} : { "Content-Type": "application/json" }),
        },
        body: body === undefined ? undefined : JSON.stringify(body),
        signal: AbortSignal.timeout(5000),
      });
    } catch (error) {
      throw new VetoCoreError(`Minecraft server unreachable (${(error as Error).message})`);
    }
  }

  private async json<T>(res: Response, okStatuses: number[]): Promise<T> {
    if (!okStatuses.includes(res.status)) {
      throw new VetoCoreError(`Unexpected HTTP ${res.status} from VetoCore`);
    }
    return (await res.json()) as T;
  }
}
