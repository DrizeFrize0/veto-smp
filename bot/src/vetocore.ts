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

export type VoteState =
  | { open: false }
  | { open: true; options: string[]; tally: number[]; votes: number };

export type CastResult =
  | { ok: true; option: number; previous: number; vote: VoteState }
  | { ok: false; reason: "not_linked" | "no_vote" | "invalid_option" };

export type PunishAction = "warn" | "kick" | "tempban" | "ban" | "unban";

export interface PunishRequest {
  action: PunishAction;
  player: string;
  duration?: string;
  reason?: string;
  staff: string;
}

export type PunishResult = { ok: true; command: string } | { ok: false; error: string };

/** The mayor system (VetoCore GET /api/town). Every field may be missing on older VetoCore versions. */
export interface TownState {
  month?: string;
  mayor?: { name: string; uuid?: string; since?: number; vetoesLeft?: number; vetoesMax?: number } | null;
  election?: {
    phase?: "none" | "signatures" | "campaign" | "voting";
    endsAt?: number;
    candidates?: { name: string; signatures?: number; votes?: number; slogan?: string }[];
  };
  recall?: { active?: boolean; phase?: "petition" | "voting"; signatures?: number; needed?: number; endsAt?: number };
  rules?: { id?: string; name: string; description?: string; kind?: "good" | "bad"; status?: string; votes?: number }[];
  suggestions?: { name: string; by?: string; votes?: number }[];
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

  async sendChat(author: string, message: string): Promise<void> {
    const res = await this.request("POST", "/api/chat", { author, message });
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

  async vote(): Promise<VoteState> {
    const res = await this.request("GET", "/api/vote");
    return this.json<VoteState>(res, [200]);
  }

  /** The mayor, election, recall and this month's rules. Null if this VetoCore has no mayor system yet. */
  async town(): Promise<TownState | null> {
    const res = await this.request("GET", "/api/town");
    if (res.status === 404) return null;
    return this.json<TownState>(res, [200]);
  }

  async castVote(discordId: string, option: number): Promise<CastResult> {
    const res = await this.request("POST", "/api/vote", { discordId, option });
    if (res.status === 404) return { ok: false, reason: "not_linked" };
    if (res.status === 409) return { ok: false, reason: "no_vote" };
    if (res.status === 400) return { ok: false, reason: "invalid_option" };
    const body = await this.json<{ option: number; previous: number } & VoteState>(res, [200]);
    return { ok: true, option: body.option, previous: body.previous, vote: body };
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
