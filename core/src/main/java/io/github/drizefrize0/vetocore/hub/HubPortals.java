package io.github.drizefrize0.vetocore.hub;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Walk into a hub portal (the water curtains in the arches) and its action runs. No portal plugin needed.
 * /hubportal add &lt;name&gt; &lt;world&gt; &lt;x1&gt; &lt;y1&gt; &lt;z1&gt; &lt;x2&gt; &lt;y2&gt; &lt;z2&gt; &lt;action...&gt; (hub-commands.txt runs it),
 * /hubportal clear, /hubportal list. A "wait:N" action (the plinths) counts down N seconds while you stay in the
 * box, with snowflakes and an action bar, and cancels if you step out.
 */
public final class HubPortals implements Listener, CommandExecutor {

    private final JavaPlugin plugin;
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private final Map<UUID, BukkitTask> channels = new HashMap<>();
    private final Consumer<Player> endNotice;
    private List<PortalRules> cached;

    /** endNotice: what the action "end" shows (EndGate's notice). */
    public HubPortals(JavaPlugin plugin, Consumer<Player> endNotice) {
        this.plugin = plugin;
        this.endNotice = endNotice;
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::idleRings, 40L, 10L);
    }

    private long ringStep;

    /** A slow ring of the portal's own particle around each plinth pad, only while someone is close. */
    private void idleRings() {
        ringStep++;
        for (PortalRules portal : portals()) {
            if (!portal.isPlinth()) {
                continue;
            }
            org.bukkit.World w = plugin.getServer().getWorld(portal.world());
            if (w == null) {
                continue;
            }
            Location c = new Location(w, (portal.minX() + portal.maxX() + 1) / 2.0, portal.minY() + 0.15,
                    (portal.minZ() + portal.maxZ() + 1) / 2.0);
            if (w.getNearbyPlayers(c, 24).isEmpty()) {
                continue;
            }
            Particle particle = particle(portal);
            for (int i = 0; i < 6; i++) {
                double a = ringStep * 0.25 + i * Math.PI / 3;
                w.spawnParticle(particle, c.clone().add(Math.cos(a) * 1.6, 0, Math.sin(a) * 1.6), 1, 0, 0.05, 0, 0);
            }
        }
    }

    private static Particle particle(PortalRules portal) {
        try {
            return Particle.valueOf(portal.particle());
        } catch (IllegalArgumentException e) {
            return Particle.SNOWFLAKE;
        }
    }

    /** Parsed once, not on every step; /hubportal add and clear refresh it. */
    private List<PortalRules> portals() {
        if (cached == null) {
            cached = plugin.getConfig().getStringList("hub.portals").stream().map(PortalRules::parse)
                    .filter(Objects::nonNull).toList();
        }
        return cached;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        BukkitTask t = channels.remove(event.getPlayer().getUniqueId());
        if (t != null) {
            t.cancel();
        }
    }

    private static boolean inside(Player p, PortalRules portal) {
        Location l = p.getLocation();
        return portal.contains(l.getWorld().getName(), l.getBlockX(), l.getBlockY(), l.getBlockZ());
    }

    /** Stand in the box for portal.waitSeconds(): count down, then run the command. Stepping out cancels. */
    private void channel(Player p, PortalRules portal) {
        UUID id = p.getUniqueId();
        if (channels.containsKey(id)) {
            return;
        }
        int total = portal.waitSeconds() * 4;          // checks every 5 ticks
        String where = portal.name().replaceFirst("^plinth_", "").replace('_', ' ');
        channels.put(id, plugin.getServer().getScheduler().runTaskTimer(plugin, new Runnable() {
            int step = 0;

            @Override
            public void run() {
                if (!p.isOnline() || !inside(p, portal)) {
                    stop();
                    if (p.isOnline()) {
                        p.sendActionBar(Component.text("Cancelled", NamedTextColor.GRAY));
                    }
                    return;
                }
                if (step >= total) {
                    stop();
                    cooldown.put(id, System.currentTimeMillis());
                    p.playSound(p.getLocation(), Sound.BLOCK_PORTAL_TRAVEL, 0.25f, 1.6f);
                    p.performCommand(portal.command());
                    return;
                }
                if (step % 4 == 0) {
                    int left = (total - step) / 4;
                    p.sendActionBar(Component.text("❄ " + where + " in " + left + "... stay on the ring", NamedTextColor.AQUA));
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, 0.8f + 0.2f * (portal.waitSeconds() - left));
                }
                Location c = p.getLocation().add(0, 0.2 + step * 0.08, 0);
                double a = step * 0.6;
                Particle themed = particle(portal);
                p.getWorld().spawnParticle(themed, c.clone().add(Math.cos(a) * 0.9, 0, Math.sin(a) * 0.9), 2, 0, 0, 0, 0);
                p.getWorld().spawnParticle(themed, c.clone().add(-Math.cos(a) * 0.9, 0, -Math.sin(a) * 0.9), 2, 0, 0, 0, 0);
                step++;
            }

            private void stop() {
                BukkitTask t = channels.remove(id);
                if (t != null) {
                    t.cancel();
                }
            }
        }, 0L, 5L));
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
            if (portal.action().equals("end")) {
                endNotice.accept(p);
                return;
            }
            long now = System.currentTimeMillis();
            if (now - cooldown.getOrDefault(p.getUniqueId(), 0L) < 3000) {
                return;
            }
            if (portal.waitSeconds() > 0) {
                channel(p, portal);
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
            cached = null;
            sender.sendMessage("Portal " + p.name() + " set: " + p.action());
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("clear")) {
            plugin.getConfig().set("hub.portals", List.of());
            plugin.saveConfig();
            cached = null;
            sender.sendMessage("Hub portals removed.");
            return true;
        }
        sender.sendMessage("Hub portals: " + (lines.isEmpty() ? "none" : String.join(" | ", lines)));
        sender.sendMessage("/hubportal add <name> <world> <x1> <y1> <z1> <x2> <y2> <z2> <command, say:message or end> | clear");
        return true;
    }
}
