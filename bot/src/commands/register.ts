import { REST, Routes } from "discord.js";
import { commands } from "./definitions.js";

/** Registers slash commands for our one server. Guild commands update instantly. */
export async function registerCommands(token: string, clientId: string, guildId: string) {
  const rest = new REST().setToken(token);
  await rest.put(Routes.applicationGuildCommands(clientId, guildId), { body: commands });
}
