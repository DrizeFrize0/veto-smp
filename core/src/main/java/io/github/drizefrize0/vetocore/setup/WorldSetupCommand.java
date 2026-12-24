package io.github.drizefrize0.vetocore.setup;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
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
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * /vetosetup world: runs the console commands in {@code setup.world-commands} once, with the world
 * spawn filled in. Sets the border around spawn (wherever the spawn ends up), the Nether border,
 * gamerules and the Chunky pregen area. Safe to run again.
 *
 * /vetosetup hub [x y z]: runs the commands in plugins/VetoCore/hub-commands.txt (written by the spawn
 * generator) around the paste point: NPC guides, holograms, leaderboards, warps, the WorldGuard region.
 * A player stands where they pasted the hub; the console gives the coordinates.
 *
 * /vetosetup ranks: runs plugins/VetoCore/ranks.txt (infra/server/luckperms-setup.txt), so the ranks can be updated
 * in game without pasting every line.
 *
 * /vetosetup patch &lt;name|all|list&gt; [confirm]: pastes hub patches at hub.center (see PatchPaster).
 * /vetosetup blend [confirm]: slopes the land around the hub into the hills (see HubBlender).
 */
public final class WorldSetupCommand implements CommandExecutor {

    private final Plugin plugin;
    private final Supplier<List<String>> commands;
    private final Supplier<Path> hubFile;
    private final java.util.function.Consumer<Location> onHub;
    private final Runnable fireworks;
    private final PatchPaster patches;
    private final HubBlender blender;

    public WorldSetupCommand(Plugin plugin, Supplier<List<String>> commands, Supplier<Path> hubFile,
                             java.util.function.Consumer<Location> onHub, Runnable fireworks, PatchPaster patches,
                             HubBlender blender) {
        this.plugin = plugin;
        this.commands = commands;
        this.hubFile = hubFile;
        this.onHub = onHub;
        this.fireworks = fireworks;
        this.patches = patches;
        this.blender = blender;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length >= 1 && args[0].equalsIgnoreCase("hub")) {
            return hub(sender, args);
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("ranks")) {
            ranks(sender);
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("patch")) {
            patches.command(sender, args);
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("blend")) {
            blender.command(sender, args);
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("fireworks")) {
            fireworks.run();
            sender.sendMessage(Component.text("Fireworks over the hub!", NamedTextColor.AQUA));
            return true;
        }
        if (args.length != 1 || !args[0].equalsIgnoreCase("world")) {
            sender.sendMessage(Component.text("Usage: /vetosetup world | ranks | hub [x y z] | patch <name|all|list> | blend | fireworks", NamedTextColor.RED));
            return true;
        }
        World world = Bukkit.getWorlds().get(0);
        Location spawn = world.getSpawnLocation();
        int ran = 0;
        for (String template : commands.get()) {
            String line = SetupTemplate.fill(template, world.getName(), spawn.getBlockX(), spawn.getBlockZ());
            run(sender, line);
            ran++;
        }
        sender.sendMessage(Component.text("Ran " + ran + " setup commands around spawn " + spawn.getBlockX() + ", "
                + spawn.getBlockZ() + ". Start the pregen overnight with /chunky start.", NamedTextColor.AQUA));
        return true;
    }

    private void ranks(CommandSender sender) {
        List<String> lines;
        try {
            lines = SetupTemplate.lines(Files.readAllLines(plugin.getDataFolder().toPath().resolve("ranks.txt"), StandardCharsets.UTF_8));
        } catch (IOException e) {
            sender.sendMessage(Component.text("Can't read plugins/VetoCore/ranks.txt. Run configure.py to copy it from the repo.", NamedTextColor.RED));
            return;
        }
        sender.sendMessage(Component.text("Setting up the ranks, about " + (lines.size() / 20 + 1) + " s...", NamedTextColor.GRAY));
        // One line a tick: LuckPerms works in the background, and the order matters (clear a rank, then fill it).
        Iterator<String> left = lines.iterator();
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            if (left.hasNext()) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), left.next());
                return;
            }
            task.cancel();
            sender.sendMessage(Component.text("Ran " + lines.size() + " rank commands. The answers are in the console log.", NamedTextColor.AQUA));
        }, 1L, 1L);
    }

    private boolean hub(CommandSender sender, String[] args) {
        World world;
        int x;
        int y;
        int z;
        if (args.length == 4) {
            try {
                x = Integer.parseInt(args[1]);
                y = Integer.parseInt(args[2]);
                z = Integer.parseInt(args[3]);
            } catch (NumberFormatException e) {
                sender.sendMessage(Component.text("x y z must be whole numbers.", NamedTextColor.RED));
                return true;
            }
            world = sender instanceof Player p ? p.getWorld() : Bukkit.getWorlds().get(0);
        } else if (sender instanceof Player p) {
            Location at = p.getLocation();
            world = at.getWorld();
            x = at.getBlockX();
            y = at.getBlockY();
            z = at.getBlockZ();
        } else {
            sender.sendMessage(Component.text("From the console: /vetosetup hub <x> <y> <z> (the paste point).", NamedTextColor.RED));
            return true;
        }
        // The music, fireworks and anything else hub-shaped use this point (saved as hub.center).
        onHub.accept(new Location(world, x + 0.5, y, z + 0.5));
        Path file = hubFile.get();
        List<String> lines;
        try {
            lines = SetupTemplate.lines(Files.readAllLines(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            sender.sendMessage(Component.text("Can't read " + file + ". Run configure.py to copy it from the repo.", NamedTextColor.RED));
            return true;
        }
        int failed = 0;
        for (String template : lines) {
            String line = SetupTemplate.fillHub(template, world.getName(), x, y, z);
            // "player: ..." lines run as you (WorldEdit selections for the WorldGuard region need a player).
            boolean ok = line.startsWith("player:")
                    ? sender instanceof Player p ? runAs(p, line.substring(7).trim()) : skip(sender, line)
                    : run(sender, line);
            if (!ok) {
                failed++;
            }
        }
        sender.sendMessage(Component.text("Hub set up around " + x + " " + y + " " + z + ": " + lines.size()
                + " commands, " + failed + " failed.", failed == 0 ? NamedTextColor.AQUA : NamedTextColor.GOLD));
        return true;
    }

    private static boolean runAs(Player player, String line) {
        String cmd = line.startsWith("/") ? line.substring(1) : line;
        // Essentials' /tp moves you a moment later, so the /setwarp on the next line saved the old spot. This moves you now.
        double[] to = SetupTemplate.teleport(cmd);
        boolean ok = to == null ? player.performCommand(cmd)
                : player.teleport(new Location(player.getWorld(), to[0], to[1], to[2], (float) to[3], (float) to[4]));
        player.sendMessage(Component.text((ok ? "✔ " : "✖ ") + "(you) " + cmd, ok ? NamedTextColor.GREEN : NamedTextColor.RED));
        return ok;
    }

    private static boolean skip(CommandSender sender, String line) {
        sender.sendMessage(Component.text("– skipped (needs a player): " + line, NamedTextColor.GRAY));
        return true;
    }

    private static boolean run(CommandSender sender, String line) {
        boolean ok;
        try {
            ok = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), line);
        } catch (RuntimeException e) {
            ok = false;
        }
        sender.sendMessage(Component.text((ok ? "✔ " : "✖ ") + line, ok ? NamedTextColor.GREEN : NamedTextColor.RED));
        return ok;
    }
}
