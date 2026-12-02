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
