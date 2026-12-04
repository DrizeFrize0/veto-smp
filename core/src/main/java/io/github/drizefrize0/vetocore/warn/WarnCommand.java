package io.github.drizefrize0.vetocore.warn;

import io.github.drizefrize0.vetocore.bot.BotNotifier;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

/**
 * /warn <player> <reason>, /warnings [player], /unwarn <id>.
 * Warnings count for {@code warn.count-days}; hitting a count in {@code warn.escalation} runs that command
 * (a tempban by default). Players who were offline see their warning the next time they join.
 */
public final class WarnCommand implements TabExecutor, Listener {

    public static final String STAFF_PERMISSION = "vetocore.warn";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
            .withZone(ZoneId.of("Asia/Amman"));

    /** Settings, re-read on every use. */
    public record Settings(int countDays, Map<Integer, String> escalation) {
    }

    private final Plugin plugin;
    private final WarnStore store;
    private final BotNotifier bot;
    private final Supplier<Settings> settings;
    private final Clock clock;

    public WarnCommand(Plugin plugin, WarnStore store, BotNotifier bot, Supplier<Settings> settings, Clock clock) {
        this.plugin = plugin;
        this.store = store;
        this.bot = bot;
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "warn" -> warn(sender, args);
            case "warnings" -> list(sender, args);
            case "unwarn" -> unwarn(sender, args);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void warn(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /warn <player> <reason>", NamedTextColor.RED));
            return;
        }
        OfflinePlayer target = find(args[0]);
        if (target == null) {
            sender.sendMessage(Component.text(args[0] + " has never joined.", NamedTextColor.RED));
            return;
        }
        String name = Optional.ofNullable(target.getName()).orElse(args[0]);
        String reason = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).trim();
        if (reason.length() > 200) {
            reason = reason.substring(0, 200);
        }
        String staff = sender instanceof Player p ? p.getName() : "Console";
        UUID uuid = target.getUniqueId();
        Player online = target.getPlayer();
        Instant now = clock.instant();
        Settings s = settings.get();
        String finalReason = reason;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                long id = store.add(uuid, name, finalReason, staff, now, online != null);
                int count = store.since(uuid, now.minus(Duration.ofDays(s.countDays()))).size();
                Optional<String> escalate = Escalation.commandFor(s.escalation(), count, name);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (online != null && online.isOnline()) {
                        showWarning(online, finalReason, count);
                    }
                    Component note = Component.text("Warned " + name + " (#" + id + ", " + count + " in "
                            + s.countDays() + " days): " + finalReason, NamedTextColor.YELLOW);
                    sender.sendMessage(note);
                    Bukkit.getOnlinePlayers().stream()
                            .filter(p -> p.hasPermission(STAFF_PERMISSION) && !p.equals(sender))
                            .forEach(p -> p.sendMessage(Component.text("[Staff] " + staff + " ", NamedTextColor.GOLD)
                                    .append(note)));
                    plugin.getLogger().info(staff + " warned " + name + ": " + finalReason);
                    escalate.ifPresent(cmd -> {
                        plugin.getLogger().info("Warning #" + count + " for " + name + " -> " + cmd);
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
                    });
                });
                bot.send("warn", Map.of("name", name, "reason", finalReason, "staff", staff, "count", count,
                        "action", escalate.orElse("")));
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not save warning", e);
                Bukkit.getScheduler().runTask(plugin, () -> sender.sendMessage(
                        Component.text("Couldn't save the warning. Check the console.", NamedTextColor.RED)));
            }
        });
    }

    private void list(CommandSender sender, String[] args) {
        boolean staff = sender.hasPermission(STAFF_PERMISSION);
        OfflinePlayer target;
        if (args.length >= 1 && staff) {
            target = find(args[0]);
        } else if (sender instanceof Player self) {
            target = self;
        } else {
            sender.sendMessage("Usage: /warnings <player>");
            return;
        }
        if (target == null) {
            sender.sendMessage(Component.text(args[0] + " has never joined.", NamedTextColor.RED));
            return;
        }
        String name = Optional.ofNullable(target.getName()).orElse("?");
        int days = settings.get().countDays();
        Instant from = clock.instant().minus(Duration.ofDays(days));
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                List<WarnStore.Warning> warnings = store.since(target.getUniqueId(), from);
                Component message = Component.text(name + ": " + warnings.size() + " warning(s) in the last "
                        + days + " days", warnings.isEmpty() ? NamedTextColor.GREEN : NamedTextColor.GOLD);
                for (WarnStore.Warning w : warnings) {
                    message = message.append(Component.newline()).append(Component.text(
                            (staff ? " #" + w.id() + " " : " - ") + DATE.format(w.at()) + ": " + w.reason()
                                    + (staff ? " (" + w.staff() + ")" : ""), NamedTextColor.YELLOW));
                }
                Component finalMessage = message;
                Bukkit.getScheduler().runTask(plugin, () -> sender.sendMessage(finalMessage));
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not read warnings", e);
            }
        });
    }

    private void unwarn(CommandSender sender, String[] args) {
        long id;
        try {
            id = args.length == 1 ? Long.parseLong(args[0].replace("#", "")) : -1;
        } catch (NumberFormatException e) {
            id = -1;
        }
        if (id < 0) {
            sender.sendMessage(Component.text("Usage: /unwarn <id>  (ids are shown in /warnings <player>)",
                    NamedTextColor.RED));
            return;
        }
        long finalId = id;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                boolean removed = store.remove(finalId);
                Bukkit.getScheduler().runTask(plugin, () -> sender.sendMessage(removed
                        ? Component.text("Removed warning #" + finalId + ".", NamedTextColor.GREEN)
                        : Component.text("No warning #" + finalId + ".", NamedTextColor.RED)));
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not remove warning", e);
            }
        });
    }

    /** Shows warnings given while the player was offline. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        Instant from = clock.instant().minus(Duration.ofDays(settings.get().countDays()));
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                List<WarnStore.Warning> unseen = store.unseen(uuid);
                if (unseen.isEmpty()) {
                    return;
                }
                int count = store.since(uuid, from).size();
                store.markSeen(uuid);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) {
                        unseen.forEach(w -> showWarning(player, w.reason(), count));
                    }
                }, 60L); // after the login/AuthMe messages
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not load warnings for " + player.getName(), e);
            }
        });
    }

    private static void showWarning(Player player, String reason, int count) {
        player.sendMessage(Component.text("⚠ You were warned: ", NamedTextColor.RED, TextDecoration.BOLD)
                .append(Component.text(reason, NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false)));
        player.sendMessage(Component.text("That's " + count + " recent warning(s). See /warnings. Appeal in a Discord ticket.",
                NamedTextColor.GRAY));
    }

    private static OfflinePlayer find(String name) {
        if (!name.matches("[A-Za-z0-9_]{1,16}")) {
            return null;
        }
        Player online = Bukkit.getPlayerExact(name);
        return online != null ? online : Bukkit.getOfflinePlayerIfCached(name);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return args.length == 1 && !"unwarn".equalsIgnoreCase(command.getName()) ? null : List.of();
    }
}
