/**
 * Changelog: every 15 minutes, look for newly merged pull requests on GitHub and post them in 📝・changelog,
 * rewritten for players by Claude (or just the title if AI is off). Internal changes are skipped.
 * Add the label "no-changelog" to a PR to skip it.
 */
import { EmbedBuilder, MessageFlags, type ChatInputCommandInteraction } from "discord.js";
import { COLORS } from "../brand.js";
import type { Ctx } from "../context.js";
import { postTo } from "../context.js";
import { isStaffMember } from "./automod.js";

export interface MergedPr { number: number; title: string; body: string; url: string; mergedAt: string; labels: string[] }

interface GithubPull { number: number; title: string; body: string | null; html_url: string; merged_at: string | null; labels: { name: string }[] }

/** Newly merged PRs after `since`, oldest first. Pure, so it's tested. */
export function newMerges(pulls: GithubPull[], since: string): MergedPr[] {
  return pulls
    .filter((p): p is GithubPull & { merged_at: string } => !!p.merged_at && p.merged_at > since)
    .map((p) => ({ number: p.number, title: p.title, body: p.body ?? "", url: p.html_url, mergedAt: p.merged_at, labels: p.labels.map((l) => l.name) }))
    .sort((a, b) => a.mergedAt.localeCompare(b.mergedAt));
}

/** Strips the bot-added attribution lines and HTML comments from a PR body. */
export function cleanBody(body: string): string {
  return body.replace(/<!--[\s\S]*?-->/g, "").replace(/^_Requested by.*$/gm, "").replace(/🤖 Generated with[\s\S]*$/m, "").trim();
}

async function fetchPulls(ctx: Ctx): Promise<GithubPull[]> {
  const res = await fetch(`https://api.github.com/repos/${ctx.config.changelogRepo}/pulls?state=closed&sort=updated&direction=desc&per_page=30`, {
    headers: {
      Accept: "application/vnd.github+json",
      "User-Agent": "veto-bot",
      ...(ctx.config.githubToken ? { Authorization: `Bearer ${ctx.config.githubToken}` } : {}),
    },
    signal: AbortSignal.timeout(15_000),
  });
  if (!res.ok) throw new Error(`GitHub HTTP ${res.status}`);
  return (await res.json()) as GithubPull[];
}

async function post(ctx: Ctx, title: string, bullets: string[], url?: string) {
  const embed = new EmbedBuilder().setColor(COLORS.sky).setTitle(`📝 ${title}`.slice(0, 256))
    .setDescription(bullets.map((b) => `• ${b}`).join("\n").slice(0, 4000) || null).setTimestamp();
  if (url) embed.setURL(url);
  await postTo(ctx, "changelog", { embeds: [embed] });
}

export async function checkChangelog(ctx: Ctx) {
  if (!ctx.config.changelogRepo || !ctx.store.channel("changelog")) return;
  const since = ctx.store.get().changelog.lastMergedAt;
  if (!since) { // first run: start from now, don't dump the whole history
    ctx.store.update((s) => { s.changelog.lastMergedAt = new Date().toISOString(); });
    return;
  }
  for (const pr of newMerges(await fetchPulls(ctx), since)) {
    if (!pr.labels.includes("no-changelog")) {
      if (ctx.ai.enabled) {
        const entry = await ctx.ai.changelog(pr.title, cleanBody(pr.body));
        if (entry?.player_facing) await post(ctx, entry.title, entry.bullets, pr.url);
        else if (!entry) await post(ctx, pr.title, [], pr.url); // AI over limit or down: plain title
      } else {
        await post(ctx, pr.title, [], pr.url);
      }
    }
    ctx.store.update((s) => { s.changelog.lastMergedAt = pr.mergedAt; });
  }
}

export function startChangelogLoop(ctx: Ctx) {
  const run = () => void checkChangelog(ctx).catch((e) => console.warn("Changelog check failed:", (e as Error).message));
  run();
  return setInterval(run, 15 * 60_000);
}

/** /changelog text:"..." for manual entries. Lines become bullets. */
export async function handleChangelogCommand(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  if (!interaction.inCachedGuild() || !isStaffMember(ctx, interaction.member)) {
    return void (await interaction.reply({ content: "Staff only.", flags: MessageFlags.Ephemeral }));
  }
  const title = interaction.options.getString("title", true);
  const bullets = interaction.options.getString("changes", true).split(/\s*\|\s*|\n/).filter(Boolean);
  await post(ctx, title, bullets);
  await interaction.reply({ content: "📝 Posted.", flags: MessageFlags.Ephemeral });
}
