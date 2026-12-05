package io.github.drizefrize0.vetocore.ranks;

import io.github.drizefrize0.vetocore.bot.BotNotifier;
import io.github.drizefrize0.vetocore.founder.FounderWindow;
import java.util.Map;
import java.time.Clock;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Statistic;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

/**
 * Checks every online player's playtime every few minutes (and on join) and gives playtime ranks.
 * The rank itself is a LuckPerms group plus rewards, done by the console commands in config.yml.
 * /rank shows your rank, playtime and how far the next one is.
 */
public final class RankService implements Listener, CommandExecutor {

    private final Plugin plugin;
    private final RankStore store;
    private final BotNotifier bot;
    private final Supplier<PlaytimeRanks> ranks;
    private final Clock clock;

    public RankService(Plugin plugin, RankStore store, BotNotifier bot, Supplier<PlaytimeRanks> ranks, Clock clock) {
        this.plugin = plugin;
        this.store = store;
        this.bot = bot;
        this.ranks = ranks;
        this.clock = clock;
    }

    public void start(int everyMinutes) {
        long ticks = Math.max(1, everyMinutes) * 60L * 20L;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::check), ticks, ticks);
    }

    /** Statistic.PLAY_ONE_MINUTE is counted in ticks despite its name. */
    static long playMinutes(Player player) {
        return player.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20L / 60L;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> check(event.getPlayer()), 40L);
    }

    /** Main thread: reads playtime, then checks the database off-thread and runs commands back on main. */
    private void check(Player player) {
        if (!player.isOnline()) {
            return;
        }
        long minutes = playMinutes(player);
        UUID uuid = player.getUniqueId();
        String name = player.getName();
        PlaytimeRanks current = ranks.get();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                Set<String> given = store.given(uuid);
                for (PlaytimeRanks.Rank rank : current.due(minutes, given)) {
                    if (!store.give(uuid, rank.id(), clock.instant())) {
                        continue;
                    }
                    Bukkit.getScheduler().runTask(plugin, () -> promote(player, name, uuid, rank));
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not check playtime rank for " + name, e);
            }
        });
    }

    private void promote(Player player, String name, UUID uuid, PlaytimeRanks.Rank rank) {
        for (String template : rank.commands()) {
            try {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), FounderWindow.command(template, name, uuid.toString()));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Skipped rank command for " + name + ": " + e.getMessage());
                return;
            }
        }
        // The bot gives the matching Discord role if the player is linked.
        bot.send("rank", Map.of("uuid", uuid.toString(), "name", name, "rank", rank.id()));
        plugin.getLogger().info(name + " reached " + rank.name() + " (" + rank.hours() + "h played)");
        Bukkit.broadcast(Component.text("❄ ", NamedTextColor.AQUA)
                .append(Component.text(name, NamedTextColor.WHITE))
                .append(Component.text(" is now a ", NamedTextColor.GRAY))
                .append(Component.text(rank.name(), NamedTextColor.AQUA, TextDecoration.BOLD))
                .append(Component.text(" (" + rank.hours() + "h played)", NamedTextColor.GRAY)));
        if (player.isOnline()) {
            player.sendMessage(Component.text("Type /rank to see your new perks and the next rank.", NamedTextColor.GRAY));
        }
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Players only.");
            return true;
        }
        PlaytimeRanks r = ranks.get();
        long minutes = playMinutes(player);
        PlaytimeRanks.Rank now = r.current(minutes);
        PlaytimeRanks.Rank next = r.next(minutes);
        player.sendMessage(Component.text("❄ Your rank", NamedTextColor.AQUA, TextDecoration.BOLD));
        player.sendMessage(Component.text("Rank: ", NamedTextColor.GRAY)
                .append(Component.text(now == null ? "Member" : now.name(), NamedTextColor.WHITE))
                .append(Component.text("  ·  Played: ", NamedTextColor.GRAY))
                .append(Component.text(PlaytimeRanks.hoursText(minutes), NamedTextColor.WHITE)));
        if (next == null) {
            player.sendMessage(Component.text("You have every playtime rank. Legend!", NamedTextColor.GOLD));
        } else {
            long left = next.hours() * 60L - minutes;
            player.sendMessage(Component.text("Next: ", NamedTextColor.GRAY)
                    .append(Component.text(next.name(), NamedTextColor.AQUA))
                    .append(Component.text(" " + PlaytimeRanks.bar(minutes, now == null ? 0 : now.hours(), next.hours()) + " ", NamedTextColor.DARK_AQUA))
                    .append(Component.text(PlaytimeRanks.hoursText(left) + " to go", NamedTextColor.GRAY)));
        }
        player.sendMessage(Component.text("All ranks and perks: /info ranks", NamedTextColor.DARK_GRAY));
        return true;
    }
}
