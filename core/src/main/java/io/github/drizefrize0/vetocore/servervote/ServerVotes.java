package io.github.drizefrize0.vetocore.servervote;

import io.github.drizefrize0.vetocore.bot.BotNotifier;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

/**
 * Rewards for voting on server lists. NuVotifier receives the vote from the list; this pays the
 * player (money + claim blocks by default), tells the server and Discord, and keeps a monthly top.
 * NuVotifier is optional: without it /vote still shows the links, votes just never arrive.
 */
public final class ServerVotes implements Listener, CommandExecutor {

    /** One server list: shown by /vote as a clickable link. */
    public record Site(String name, String url) {
    }

    public record Settings(boolean enabled, Duration cooldown, ZoneId zone, List<String> rewards,
                           boolean broadcast, List<Site> sites, List<String> monthlyWinnerCommands) {
    }

    private static final String VOTIFIER_EVENT = "com.vexsoftware.votifier.model.VotifierEvent";

    private final Plugin plugin;
    private final ServerVoteStore store;
    private final BotNotifier bot;
    private final Supplier<Settings> settings;
    private final Clock clock;

    public ServerVotes(Plugin plugin, ServerVoteStore store, BotNotifier bot, Supplier<Settings> settings, Clock clock) {
        this.plugin = plugin;
        this.store = store;
        this.bot = bot;
        this.settings = settings;
        this.clock = clock;
    }

    /** Registers the join listener, and the vote listener if NuVotifier is installed. */
    @SuppressWarnings("unchecked")
    public void start() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Plugin votifier = Bukkit.getPluginManager().getPlugin("Votifier");
        if (votifier == null) {
            votifier = Bukkit.getPluginManager().getPlugin("NuVotifier");
        }
        if (votifier == null || !votifier.isEnabled()) {
            plugin.getLogger().info("NuVotifier isn't installed: /vote shows the links, but votes can't be rewarded.");
        } else {
            try {
                // Found by name, so VetoCore needs no NuVotifier jar to build or to run without it.
                Class<? extends Event> type = (Class<? extends Event>) Class.forName(
                        VOTIFIER_EVENT, true, votifier.getClass().getClassLoader());
                Bukkit.getPluginManager().registerEvent(type, this, EventPriority.NORMAL, (listener, event) -> {
                    if (type.isInstance(event)) {
                        onVotifierEvent(event);
                    }
                }, plugin);
                plugin.getLogger().info("NuVotifier found: server-list votes are rewarded.");
            } catch (ClassNotFoundException | ClassCastException e) {
                plugin.getLogger().warning("NuVotifier is installed but its vote event wasn't found. Votes won't be rewarded.");
            }
        }
        // Monthly top voter shout-out: check now and every hour.
        Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::announceLastMonth, 20L * 30, 20L * 60 * 60);
    }

    private void onVotifierEvent(Event event) {
        try {
            Object vote = event.getClass().getMethod("getVote").invoke(event);
            Method username = vote.getClass().getMethod("getUsername");
            Method service = vote.getClass().getMethod("getServiceName");
            String name = String.valueOf(username.invoke(vote)).trim();
            String site = VoteRules.cleanService(String.valueOf(service.invoke(vote)));
            // NuVotifier fires on the main thread on current versions; be safe if it ever doesn't.
            if (Bukkit.isPrimaryThread()) {
                onVote(name, site);
            } else {
                Bukkit.getScheduler().runTask(plugin, () -> onVote(name, site));
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Could not read a vote from NuVotifier", e);
        }
    }

    /** Main thread. A vote for a name that has never joined is logged and dropped. */
    void onVote(String name, String service) {
        Settings s = settings.get();
        if (!s.enabled()) {
            return;
        }
        if (!VoteRules.validName(name)) {
            plugin.getLogger().info("Vote from " + service + " for an invalid name was ignored.");
            return;
        }
        Player online = Bukkit.getPlayerExact(name);
        UUID uuid;
        String realName;
        if (online != null) {
            uuid = online.getUniqueId();
            realName = online.getName();
        } else {
            OfflinePlayer known = Bukkit.getOfflinePlayerIfCached(name);
            if (known == null || known.getName() == null) {
                plugin.getLogger().info("Vote from " + service + " for " + name + ", who has never joined. Ignored.");
                return;
            }
            uuid = known.getUniqueId();
            realName = known.getName();
        }
        Instant now = clock.instant();
        boolean deliverNow = online != null;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            int monthCount;
            try {
                if (VoteRules.isRepeat(store.last(uuid, service), now, s.cooldown())) {
                    plugin.getLogger().info("Repeat vote from " + service + " for " + realName + " ignored.");
                    return;
                }
                store.add(uuid, realName, service, now, deliverNow);
                YearMonth month = VoteRules.month(now, s.zone());
                monthCount = store.count(uuid, VoteRules.start(month, s.zone()), VoteRules.start(month.plusMonths(1), s.zone()));
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not save a vote for " + realName, e);
                return;
            }
            bot.send("server_vote", Map.of("name", realName, "service", service, "month", monthCount));
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (s.broadcast()) {
                    Bukkit.broadcast(Component.text("🗳 ", NamedTextColor.AQUA)
                            .append(Component.text(realName, NamedTextColor.WHITE, TextDecoration.BOLD))
                            .append(Component.text(" voted for Veto on " + service + "! ", NamedTextColor.GRAY))
                            .append(Component.text("/vote", NamedTextColor.AQUA)
                                    .clickEvent(ClickEvent.runCommand("/vote"))
                                    .hoverEvent(HoverEvent.showText(Component.text("Vote and get rewards"))))
                            .append(Component.text(" to get rewards too.", NamedTextColor.GRAY)));
                }
                if (deliverNow) {
                    Player player = Bukkit.getPlayer(uuid);
                    reward(realName, List.of(service), player);
                } else {
                    plugin.getLogger().info(realName + " voted while offline. Reward waits until they join.");
                }
            });
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        String name = player.getName();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            List<String> pending;
            try {
                pending = store.takePending(uuid);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not read pending votes for " + name, e);
                return;
            }
            if (!pending.isEmpty()) {
                // A short wait so the message isn't lost under the join spam (and after AuthMe login on cracked accounts).
                Bukkit.getScheduler().runTaskLater(plugin, () -> reward(name, pending, Bukkit.getPlayer(uuid)), 20L * 5);
            }
        });
    }

    /** Main thread. Runs the reward commands once per vote. */
    private void reward(String name, List<String> services, Player player) {
        List<String> templates = settings.get().rewards();
        for (String service : services) {
            for (String template : templates) {
                try {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), VoteRules.command(template, name, service));
                } catch (RuntimeException e) {
                    plugin.getLogger().warning("Vote reward command failed for " + name + ": " + template + " (" + e.getMessage() + ")");
                }
            }
        }
        if (player != null && player.isOnline()) {
            String what = services.size() == 1 ? "your vote" : "your " + services.size() + " votes";
            player.sendMessage(Component.text("✔ Thanks for " + what + "! ", NamedTextColor.GREEN, TextDecoration.BOLD)
                    .append(Component.text("Rewards are in. Vote again tomorrow with /vote.", NamedTextColor.GRAY)
                            .decoration(TextDecoration.BOLD, false)));
        }
    }

    /** Async. Once a month: tell Discord and the server who voted most last month. */
    private void announceLastMonth() {
        Settings s = settings.get();
        if (!s.enabled()) {
            return;
        }
        YearMonth last = VoteRules.month(clock.instant(), s.zone()).minusMonths(1);
        try {
            String done = store.meta("announced");
            if (done == null) {
                // First start: don't announce a month nobody could vote in.
                store.setMeta("announced", last.toString());
                return;
            }
            if (YearMonth.parse(done).compareTo(last) >= 0) {
                return;
            }
            store.setMeta("announced", last.toString());
            List<ServerVoteStore.Count> top = store.top(VoteRules.start(last, s.zone()), VoteRules.start(last.plusMonths(1), s.zone()), 3);
            if (top.isEmpty()) {
                return;
            }
            List<Map<String, Object>> rows = new ArrayList<>();
            for (ServerVoteStore.Count c : top) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("name", c.name());
                row.put("votes", c.votes());
                rows.add(row);
            }
            bot.send("vote_month", Map.of("month", last.toString(), "top", rows));
            String winner = top.get(0).name();
            Bukkit.getScheduler().runTask(plugin, () -> {
                Bukkit.broadcast(Component.text("🏆 Top voter of " + monthName(last) + ": ", NamedTextColor.GOLD, TextDecoration.BOLD)
                        .append(Component.text(winner + " (" + top.get(0).votes() + " votes). Thank you!", NamedTextColor.WHITE)
                                .decoration(TextDecoration.BOLD, false)));
                for (String template : s.monthlyWinnerCommands()) {
                    try {
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), VoteRules.command(template, winner, "monthly"));
                    } catch (RuntimeException e) {
                        plugin.getLogger().warning("Monthly winner command failed: " + template + " (" + e.getMessage() + ")");
                    }
                }
            });
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Could not announce last month's top voters", e);
        }
    }

    private static String monthName(YearMonth month) {
        String name = month.getMonth().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH);
        return name + " " + month.getYear();
    }

    // ---- /vote and /topvoters ------------------------------------------------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Settings s = settings.get();
        if (command.getName().equalsIgnoreCase("topvoters")) {
            topVoters(sender, s);
            return true;
        }
        sender.sendMessage(Component.text("Vote for Veto SMP", NamedTextColor.AQUA, TextDecoration.BOLD));
        if (s.sites().isEmpty()) {
            sender.sendMessage(Component.text("Vote links go up at launch. Check back soon!", NamedTextColor.GRAY));
            return true;
        }
        int i = 1;
        for (Site site : s.sites()) {
            sender.sendMessage(Component.text(" " + i++ + ". ", NamedTextColor.GRAY)
                    .append(Component.text(site.name(), NamedTextColor.WHITE, TextDecoration.UNDERLINED)
                            .clickEvent(ClickEvent.openUrl(site.url()))
                            .hoverEvent(HoverEvent.showText(Component.text("Click to open " + site.url())))));
        }
        sender.sendMessage(Component.text("Each vote: " + rewardText(s) + ". Once a day per site.", NamedTextColor.GRAY));
        if (sender instanceof Player player) {
            UUID uuid = player.getUniqueId();
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                try {
                    YearMonth month = VoteRules.month(clock.instant(), s.zone());
                    int count = store.count(uuid, VoteRules.start(month, s.zone()), VoteRules.start(month.plusMonths(1), s.zone()));
                    Bukkit.getScheduler().runTask(plugin, () -> player.sendMessage(
                            Component.text("You've voted " + count + (count == 1 ? " time" : " times") + " this month. /topvoters", NamedTextColor.GRAY)));
                } catch (Exception e) {
                    plugin.getLogger().log(Level.WARNING, "Could not count votes", e);
                }
            });
        }
        return true;
    }

    /** "money and claim blocks", from what the reward commands look like. Just for the /vote text. */
    static String rewardText(Settings s) {
        boolean money = false;
        boolean blocks = false;
        for (String r : s.rewards()) {
            String lower = r.toLowerCase(java.util.Locale.ROOT);
            money |= lower.contains("eco give");
            blocks |= lower.contains("claimblocks");
        }
        if (money && blocks) {
            return "money and claim blocks";
        }
        return money ? "money" : blocks ? "claim blocks" : "a reward";
    }

    private void topVoters(CommandSender sender, Settings s) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                YearMonth month = VoteRules.month(clock.instant(), s.zone());
                List<ServerVoteStore.Count> top = store.top(VoteRules.start(month, s.zone()), VoteRules.start(month.plusMonths(1), s.zone()), 10);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    sender.sendMessage(Component.text("Top voters, " + monthName(month), NamedTextColor.GOLD, TextDecoration.BOLD));
                    if (top.isEmpty()) {
                        sender.sendMessage(Component.text("Nobody has voted yet this month. Be first: /vote", NamedTextColor.GRAY));
                    }
                    int rank = 1;
                    for (ServerVoteStore.Count c : top) {
                        sender.sendMessage(Component.text(" " + rank++ + ". ", NamedTextColor.GRAY)
                                .append(Component.text(c.name(), NamedTextColor.WHITE))
                                .append(Component.text(" " + c.votes(), NamedTextColor.AQUA)));
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not read top voters", e);
            }
        });
    }
}
