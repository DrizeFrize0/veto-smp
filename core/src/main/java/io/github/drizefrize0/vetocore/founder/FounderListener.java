package io.github.drizefrize0.vetocore.founder;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

/**
 * Gives the Founder tag to everyone who joins before founder.until.
 * The tag itself is a LuckPerms group, given by running the commands in config.yml.
 */
public final class FounderListener implements Listener {

    private final Plugin plugin;
    private final FounderStore store;
    private final Supplier<FounderWindow> window;
    private final Supplier<List<String>> commands;
    private final Clock clock;

    public FounderListener(Plugin plugin, FounderStore store, Supplier<FounderWindow> window,
                           Supplier<List<String>> commands, Clock clock) {
        this.plugin = plugin;
        this.store = store;
        this.window = window;
        this.commands = commands;
        this.clock = clock;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Instant now = clock.instant();
        if (!window.get().isOpen(now)) {
            return;
        }
        Player player = event.getPlayer();
        String name = player.getName();
        String uuid = player.getUniqueId().toString();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                if (!store.add(player.getUniqueId(), name, now)) {
                    return; // already a founder
                }
                plugin.getLogger().info(name + " is now a Founder (#" + store.count() + ")");
                Bukkit.getScheduler().runTask(plugin, () -> {
                    for (String template : commands.get()) {
                        try {
                            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), FounderWindow.command(template, name, uuid));
                        } catch (IllegalArgumentException e) {
                            // A name that isn't a real Minecraft name never reaches the console.
                            plugin.getLogger().warning("Skipped Founder command for " + name + ": " + e.getMessage());
                            return;
                        }
                    }
                    if (player.isOnline()) {
                        player.sendMessage(Component.text("\ue004 You're a Veto Founder! ", NamedTextColor.GOLD, TextDecoration.BOLD)
                                .append(Component.text("You keep this tag in every season.", NamedTextColor.GRAY)
                                        .decoration(TextDecoration.BOLD, false)));
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not give Founder to " + name, e);
            }
        });
    }
}
