import { MessageFlags, type ChatInputCommandInteraction } from "discord.js";
import type { Ctx } from "../context.js";
import { applyLayout, missingPowers, snapshot } from "./apply.js";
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
    await interaction.editReply(changes.length ? `**/setup would change:**\n${clip(changes)}\n\nPermissions are always reset to the layout.` : "Everything already matches. /setup would only refresh permissions and panels.");
    return;
  }
  await interaction.editReply("⏳ Building the server… this takes about a minute.");
  const { plan, warnings } = await applyLayout(interaction.guild, ctx.store, `/setup by ${interaction.user.username}`);
  const grandfathered = await grandfatherMembers(ctx, interaction.guild);
  await publishPanels(ctx);
  if (grandfathered) warnings.push(`Gave **Member** to ${grandfathered} people who were already here, so they skip verification.`);
  const changes = describePlan(plan);
  await interaction.editReply(
    `✅ **Done.** ${changes.length ? `Changed:\n${clip(changes, 1400)}` : "Everything already matched; permissions and panels refreshed."}` +
      (warnings.length ? `\n\n⚠️ ${warnings.join("\n⚠️ ")}` : ""),
  );
}
