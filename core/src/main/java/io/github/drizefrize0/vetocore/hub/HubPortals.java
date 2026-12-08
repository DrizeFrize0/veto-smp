package io.github.drizefrize0.vetocore.hub;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Walk into a hub portal (the water curtains in the arches) and its action runs. No portal plugin needed.
 * /hubportal add &lt;name&gt; &lt;world&gt; &lt;x1&gt; &lt;y1&gt; &lt;z1&gt; &lt;x2&gt; &lt;y2&gt; &lt;z2&gt; &lt;action...&gt; (hub-commands.txt runs it),
 * /hubportal clear, /hubportal list.
 */
public final class HubPortals implements Listener, CommandExecutor {

    private final JavaPlugin plugin;
    private final Map<UUID, Long> cooldown = new HashMap<>();

    public HubPortals(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    private List<PortalRules> portals() {
        return plugin.getConfig().getStringList("hub.portals").stream().map(PortalRules::parse).filter(Objects::nonNull).toList();
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location to = event.getTo();
        Location from = event.getFrom();
        if (to.getBlockX() == from.getBlockX() && to.getBlockY() == from.getBlockY() && to.getBlockZ() == from.getBlockZ()) {
            return;
        }
        Player p = event.getPlayer();
        for (PortalRules portal : portals()) {
            if (!portal.contains(to.getWorld().getName(), to.getBlockX(), to.getBlockY(), to.getBlockZ())) {
                continue;
            }
            long now = System.currentTimeMillis();
            if (now - cooldown.getOrDefault(p.getUniqueId(), 0L) < 3000) {
                return;
            }
            cooldown.put(p.getUniqueId(), now);
            p.playSound(p.getLocation(), Sound.BLOCK_PORTAL_TRAVEL, 0.25f, 1.6f);
            if (portal.action().startsWith("say:")) {
                p.sendMessage(Component.text(portal.action().substring(4).trim(), NamedTextColor.LIGHT_PURPLE));
                // step them back out so they don't stand in the water
                p.teleport(from.clone().subtract(to.toVector().subtract(from.toVector()).multiply(2)));
            } else {
                p.performCommand(portal.action());
            }
            return;
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        List<String> lines = plugin.getConfig().getStringList("hub.portals");
        if (args.length >= 10 && args[0].equalsIgnoreCase("add")) {
            PortalRules p = PortalRules.parse(String.join(";", Arrays.copyOfRange(args, 1, 9)) + ";"
                    + String.join(" ", Arrays.copyOfRange(args, 9, args.length)));
            if (p == null) {
                sender.sendMessage("Coordinates must be whole numbers.");
                return true;
            }
            plugin.getConfig().set("hub.portals", PortalRules.withPortal(lines, p));
            plugin.saveConfig();
            sender.sendMessage("Portal " + p.name() + " set: " + p.action());
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("clear")) {
            plugin.getConfig().set("hub.portals", List.of());
            plugin.saveConfig();
            sender.sendMessage("Hub portals removed.");
            return true;
        }
        sender.sendMessage("Hub portals: " + (lines.isEmpty() ? "none" : String.join(" | ", lines)));
        sender.sendMessage("/hubportal add <name> <world> <x1> <y1> <z1> <x2> <y2> <z2> <command or say:message> | clear");
        return true;
    }
}
