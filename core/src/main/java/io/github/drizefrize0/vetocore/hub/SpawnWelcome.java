package io.github.drizefrize0.vetocore.hub;

import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * What you see when you walk into spawn (replaces WorldGuard's plain greeting title). The first time ever: a big title with
 * chimes and snow, then a card in chat with buttons. After that: the spawn's name and who is mayor, small, and not again
 * within a few minutes. It waits for your first step, so it never plays behind the login screen (AuthMe holds you still).
 */
public final class SpawnWelcome implements Listener {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final int HALF_X = 97;
    private static final int HALF_Z = 100;
    private static final long QUIET_MS = 5 * 60_000L;
    private static final float[] CHIMES = {0.8f, 1.0f, 1.2f, 1.6f};

    private final JavaPlugin plugin;
    private final Supplier<Location> center;
    private final UnaryOperator<String> placeholders;
    private final NamespacedKey seen;
    private final Set<UUID> inside = new HashSet<>();
    private final Map<UUID, Long> shown = new HashMap<>();

    public SpawnWelcome(JavaPlugin plugin, Supplier<Location> center, UnaryOperator<String> placeholders) {
        this.plugin = plugin;
        this.center = center;
        this.placeholders = placeholders;
        this.seen = new NamespacedKey(plugin, "spawn_welcomed");
    }

    private boolean atSpawn(Location at) {
        Location hub = center.get();
        if (hub == null || !hub.getWorld().equals(at.getWorld())) {
            return false;
        }
        double dy = at.getY() - hub.getY();
        return Math.abs(at.getX() - hub.getX()) <= HALF_X && dy > -12 && dy < 74
                && Math.abs(at.getZ() - hub.getZ() - plugin.getConfig().getInt("hub.plaza-offset", -30)) <= HALF_Z;
    }

    // MONITOR: AuthMe has already put players who aren't logged in back on their spot by now.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY() && from.getBlockZ() == to.getBlockZ()) {
            return;
        }
        UUID id = event.getPlayer().getUniqueId();
        if (!atSpawn(to)) {
            inside.remove(id);
            return;
        }
        if (!inside.add(id) || !plugin.getConfig().getBoolean("hub.welcome.enabled", true)) {
            return;
        }
        Player p = event.getPlayer();
        long now = System.currentTimeMillis();
        if (!p.getPersistentDataContainer().has(seen, PersistentDataType.BYTE)) {
            p.getPersistentDataContainer().set(seen, PersistentDataType.BYTE, (byte) 1);
            shown.put(id, now);
            first(p);
        } else if (now - shown.getOrDefault(id, 0L) > QUIET_MS) {
            shown.put(id, now);
            again(p);
        }
    }

    /** The login has its own "welcome back", so the small spawn title stays away right after it. */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        shown.put(event.getPlayer().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        inside.remove(event.getPlayer().getUniqueId());
        shown.remove(event.getPlayer().getUniqueId());
    }

    private void first(Player p) {
        p.showTitle(Title.title(MINI.deserialize("<gradient:#4FC3F7:#E3F6FF:#4FC3F7><b>VETO SMP</b></gradient>"),
                MINI.deserialize("<#BFD3E6>The mayor makes the laws. <white>You pick the mayor."),
                Title.Times.times(Duration.ofMillis(600), Duration.ofMillis(4200), Duration.ofMillis(1000))));
        for (int i = 0; i < CHIMES.length; i++) {
            float pitch = CHIMES[i];
            double turn = i * Math.PI / 2;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline()) {
                    return;
                }
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, pitch);
                for (int k = 0; k < 16; k++) {
                    double a = turn + k * Math.PI / 8;
                    p.spawnParticle(Particle.SNOWFLAKE, p.getLocation().add(Math.cos(a) * 2, 0.4 + k * 0.1, Math.sin(a) * 2), 1, 0, 0, 0, 0);
                }
            }, 4L + i * 6L);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) {
                card(p);
            }
        }, 110L);
    }

    private void card(Player p) {
        for (String line : List.of("",
                "  <gradient:#4FC3F7:#E3F6FF><b>❄ Welcome to the Capitol, <name></b></gradient>",
                "  <#BFD3E6>You have a starter kit and nobody has a clue who you are. Fix that:",
                "",
                "  <hover:show_text:'<gray>Teleports you somewhere random to build'><click:run_command:'/tpr'><#7CB342><b>[ Find land ]</b></click></hover>"
                        + "  <hover:show_text:'<gray>Claims, money, clans, elections: all in one book'><click:run_command:'/guide'><#FFD54F><b>[ How it works ]</b></click></hover>"
                        + "  <hover:show_text:'<gray>Short, and they are enforced'><click:run_command:'/rules'><#4FC3F7><b>[ Rules ]</b></click></hover>"
                        + "  <hover:show_text:'<gray>vetosmp.net/discord'><click:open_url:'https://vetosmp.net/discord'><#B39DDB><b>[ Discord ]</b></click></hover>",
                "")) {
            p.sendMessage(line.isEmpty() ? Component.empty() : MINI.deserialize(line, Placeholder.unparsed("name", p.getName())));
        }
        p.playSound(p.getLocation(), Sound.UI_TOAST_IN, 0.8f, 1f);
    }

    private void again(Player p) {
        String name = plugin.getConfig().getString("hub.welcome.name", "The Frost Vault");
        p.showTitle(Title.title(Component.empty(), MINI.deserialize("<#4FC3F7>❄ <gradient:#BFE9FF:#FFFFFF:#BFE9FF><name></gradient> <#4FC3F7>❄",
                Placeholder.unparsed("name", name)),
                Title.Times.times(Duration.ofMillis(400), Duration.ofMillis(1600), Duration.ofMillis(600))));
        p.sendActionBar(MINI.deserialize("<#FFD54F>Mayor: <white><mayor>  <dark_gray>|  <#4FC3F7>Law: <white><law>",
                Placeholder.unparsed("mayor", placeholders.apply("%vetocore_mayor%")),
                Placeholder.unparsed("law", placeholders.apply("%vetocore_rule_active%"))));
    }
}
