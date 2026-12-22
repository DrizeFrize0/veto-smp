import { MessageFlags, type ChatInputCommandInteraction } from "discord.js";
import { postTo, type Ctx } from "../context.js";
import { applyLayout, explain, missingPowers, setupRunning, snapshot, whileSetupRuns } from "./apply.js";
import { publishPanels } from "./panels.js";
import { grandfatherMembers } from "../features/verify.js";
import { describePlan, makePlan } from "./plan.js";

function clip(lines: string[], max = 1800): string {
  const text = lines.map((l) => `• ${l}`).join("\n");
  return text.length <= max ? text : `${text.slice(0, max)}\n…`;
}

export async function handleSetup(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  if (!interaction.inCachedGuild()) return;
  await interaction.deferReply({ flags: MessageFlags.Ephemeral });
  const problem = missingPowers(interaction.guild);
  if (problem) {
    await interaction.editReply(problem);
    return;
  }
  if (interaction.options.getBoolean("preview")) {
    await interaction.guild.roles.fetch();
    await interaction.guild.channels.fetch();
    const changes = describePlan(makePlan(snapshot(interaction.guild), ctx.store.get()));
    await interaction.editReply(changes.length ? `**/setup would change:**\n${clip(changes)}\n\nPermissions that were changed by hand are reset too.` : "Everything already matches. /setup would only fix permissions and messages.");
    return;
  }
  if (setupRunning()) {
    await interaction.editReply("⏳ /setup is already running. Wait for that one to finish.");
    return;
  }
  await whileSetupRuns(() => runSetup(ctx, interaction));
}

async function runSetup(ctx: Ctx, interaction: ChatInputCommandInteraction<"cached">) {
  const { guild, user } = interaction;
  const started = Date.now();
  const seconds = () => Math.round((Date.now() - started) / 1000);
  console.log(`/setup: started by ${user.username}`);

  // Progress is a nice-to-have: at most one edit every 2 seconds, never waited for, never allowed to break the run.
  let lastEdit = 0;
  const progress = (text: string) => {
    if (Date.now() - lastEdit < 2_000) return;
    lastEdit = Date.now();
    void interaction.editReply(`⏳ ${text} · ${seconds()}s`).catch(() => undefined);
  };
  progress("Checking what's different");

  let text: string;
  try {
    const { plan, warnings, failed } = await applyLayout(guild, ctx.store, `/setup by ${user.username}`, progress);
    const grandfathered = await grandfatherMembers(ctx, guild).catch((error) => {
      failed.push(`Member role for existing people: ${explain(error)}`);
      return 0;
    });
    failed.push(...await publishPanels(ctx, progress));
    if (grandfathered) warnings.push(`Gave **Member** to ${grandfathered} people who were already here, so they skip verification.`);
    text = report(describePlan(plan), warnings, failed, seconds());
    console.log(`/setup: finished in ${seconds()}s, ${failed.length} steps failed`);
  } catch (error) {
    console.error(`/setup: stopped after ${seconds()}s:`, error);
    text = `❌ **/setup stopped after ${seconds()}s:** ${explain(error)}\nWhat it did so far is saved. Run /setup again to finish.`;
  }
  // Discord drops the private reply after 15 minutes. Then the result goes to staff-log, so it's never lost.
  await interaction.editReply(text).catch(() => postTo(ctx, "staffLog", text));
}

/** The final message. Problems come first, so a long list of changes can't push them out. */
export function report(changes: string[], warnings: string[], failed: string[], seconds: number): string {
  return [
    failed.length ? `⚠️ **Finished in ${seconds}s, but ${failed.length} steps didn't work.** Run /setup again: it only redoes what's missing.\n${clip(failed, 900)}` : `✅ **Done in ${seconds}s.**`,
    ...(warnings.length ? [`⚠️ ${warnings.join("\n⚠️ ").slice(0, 400)}`] : []),
    changes.length ? `**Differences found:**\n${clip(changes, 500)}` : "Channels and roles already matched the layout.",
  ].join("\n\n");
}
