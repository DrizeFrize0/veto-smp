package io.github.drizefrize0.vetocore.endgate;

import io.github.drizefrize0.vetocore.bot.BotNotifier;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Keeps the End shut until the opening event. Players (and items or mobs) that walk into an End
 * portal stay where they are. Staff open it live with /endgate open: everyone gets a title and a
 * sound, and Discord gets an announcement. The setting is saved in config.yml (end.open).
 */
public final class EndGate implements Listener, TabExecutor {

    private final JavaPlugin plugin;
    private final BotNotifier bot;

    public EndGate(JavaPlugin plugin, BotNotifier bot) {
        this.plugin = plugin;
        this.bot = bot;
    }

    private boolean open() {
        return plugin.getConfig().getBoolean("end.open", false);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent event) {
        if (open() || event.getCause() != PlayerTeleportEvent.TeleportCause.END_PORTAL) {
            return;
        }
        if (event.getPlayer().hasPermission("vetocore.endgate.bypass")) {
            return;
        }
        event.setCancelled(true);
        event.getPlayer().sendActionBar(Component.text("The End is locked. It opens at a live event, watch #announcements!",
                NamedTextColor.LIGHT_PURPLE));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityPortal(EntityPortalEvent event) {
        World to = event.getTo() == null ? null : event.getTo().getWorld();
        if (!open() && to != null && to.getEnvironment() == World.Environment.THE_END) {
            event.setCancelled(true);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? "status" : args[0].toLowerCase(java.util.Locale.ROOT);
        switch (action) {
            case "open" -> {
                if (open()) {
                    sender.sendMessage(Component.text("The End is already open.", NamedTextColor.GRAY));
                    return true;
                }
                set(true);
                Title title = Title.title(
                        Component.text("THE END IS OPEN", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD),
                        Component.text("Find a stronghold. The dragon is waiting.", NamedTextColor.GRAY),
                        Title.Times.times(Duration.ofMillis(500), Duration.ofSeconds(5), Duration.ofSeconds(1)));
                for (Player player : Bukkit.getOnlinePlayers()) {
                    player.showTitle(title);
                    player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.8f, 1f);
                }
                Bukkit.broadcast(Component.text("✦ The End is now open! Good luck.", NamedTextColor.LIGHT_PURPLE));
                bot.send("end_open", Map.of("by", sender.getName()));
            }
            case "close" -> {
                set(false);
                sender.sendMessage(Component.text("The End is locked again. Players already inside stay there.",
                        NamedTextColor.YELLOW));
            }
            case "status" -> sender.sendMessage(Component.text("The End is " + (open() ? "OPEN" : "LOCKED") + ".",
                    open() ? NamedTextColor.GREEN : NamedTextColor.RED));
            default -> sender.sendMessage(Component.text("Usage: /endgate <open|close|status>", NamedTextColor.RED));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return args.length == 1 ? List.of("open", "close", "status") : List.of();
    }

    private void set(boolean value) {
        plugin.getConfig().set("end.open", value);
        plugin.saveConfig();
    }
}
