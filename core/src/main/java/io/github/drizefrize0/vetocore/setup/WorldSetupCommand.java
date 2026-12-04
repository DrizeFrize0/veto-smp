package io.github.drizefrize0.vetocore.setup;

import java.util.List;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

/**
 * /vetosetup world: runs the console commands in {@code setup.world-commands} once, with the world
 * spawn filled in. Sets the border around spawn (wherever the spawn ends up), the Nether border,
 * gamerules and the Chunky pregen area. Safe to run again.
 */
public final class WorldSetupCommand implements CommandExecutor {

    private final Supplier<List<String>> commands;

    public WorldSetupCommand(Supplier<List<String>> commands) {
        this.commands = commands;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1 || !args[0].equalsIgnoreCase("world")) {
            sender.sendMessage(Component.text("Usage: /vetosetup world", NamedTextColor.RED));
            return true;
        }
        World world = Bukkit.getWorlds().get(0);
        Location spawn = world.getSpawnLocation();
        int ran = 0;
        for (String template : commands.get()) {
            String line = SetupTemplate.fill(template, world.getName(), spawn.getBlockX(), spawn.getBlockZ());
            boolean ok = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), line);
            sender.sendMessage(Component.text((ok ? "✔ " : "✖ ") + line,
                    ok ? NamedTextColor.GREEN : NamedTextColor.RED));
            ran++;
        }
        sender.sendMessage(Component.text("Ran " + ran + " setup commands around spawn " + spawn.getBlockX() + ", "
                + spawn.getBlockZ() + ". Start the pregen overnight with /chunky start.", NamedTextColor.AQUA));
        return true;
    }
}
