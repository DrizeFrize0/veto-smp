/** One-off script: tells Discord about the slash commands. Run with `npm run register`. */
import { REST, Routes } from "discord.js";
import { loadConfig } from "../config.js";
import { commands } from "./definitions.js";

const config = loadConfig();
const rest = new REST().setToken(config.discordToken);
await rest.put(Routes.applicationGuildCommands(config.clientId, config.guildId), { body: commands });
console.log(`Registered ${commands.length} commands in guild ${config.guildId}.`);
