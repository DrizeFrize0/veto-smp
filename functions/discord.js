/**
 * vetosmp.net/discord : always sends people to the current Discord invite.
 *
 * The bot keeps a never-expiring invite and makes a new one if it ever stops working
 * (bot/src/features/invite.ts), then tells /api/live. This just redirects to whatever it last said,
 * so the link in game, on the tab list and in posts never goes dead.
 */
import { FALLBACK_INVITE, readSnapshot } from "./api/live.js";

export async function onRequest({ env }) {
  const snapshot = await readSnapshot(env);
  const code = snapshot?.invite || FALLBACK_INVITE;
  return new Response(null, {
    status: 302,
    headers: { Location: `https://discord.gg/${code}`, "Cache-Control": "public, max-age=60" },
  });
}
