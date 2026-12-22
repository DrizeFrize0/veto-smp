package io.github.drizefrize0.vetocore.invite;

import io.github.drizefrize0.vetocore.bot.BotNotifier;
import io.github.drizefrize0.vetocore.guard.GuardStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Invite rewards. A new player types /invitedby <friend> in their first hour. Once they've played
 * two hours the invite counts: the new player gets a reward, and the friend gets one at 1, 3 and 5
 * invites. Same-network invites don't count (that's how alts would farm it). The top inviter of the
 * race wins a rank for a month.
 */
public final class Invites implements TabExecutor {

    public record Settings(boolean enabled, int claimWithinMinutes, int requiredMinutes, int maxPerInviter,
                           List<InviteRules.Milestone> milestones, List<String> inviteeCommands,
                           InviteRules.Race race) { // race: null = no race
    }

    private static final int TOP = 10;

    private final Plugin plugin;
    private final InviteStore store;
    private final GuardStore guard;
    private final BotNotifier bot;
    private final Supplier<Settings> settings;
    private final Clock clock;
    private final Consumer<List<InviteRules.Standing>> board;
    private String noWinnerLogged = "";

    public Invites(Plugin plugin, InviteStore store, GuardStore guard, BotNotifier bot, Supplier<Settings> settings, Clock clock,
                   Consumer<List<InviteRules.Standing>> board) {
        this.plugin = plugin;
        this.store = store;
        this.guard = guard;
        this.bot = bot;
        this.settings = settings;
        this.clock = clock;
        this.board = board;
    }

    /** Checks online players every 5 minutes: finished invites pay out, inviters collect what they're owed. */
    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L * 60, 20L * 60 * 5);
    }

    private void tick() {
        Settings s = settings.get();
        if (!s.enabled()) {
            return;
        }
        List<UUID> ready = new ArrayList<>();
        List<UUID> online = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            online.add(p.getUniqueId());
            if (InviteRules.minutes(p.getStatistic(Statistic.PLAY_ONE_MINUTE)) >= s.requiredMinutes()) {
                ready.add(p.getUniqueId());
            }
        }
        Instant now = clock.instant();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                for (UUID uuid : ready) {
                    Optional<InviteStore.Invite> invite = store.of(uuid);
                    if (invite.isPresent() && invite.get().rewardedAt() == null && !invite.get().blocked()) {
                        InviteStore.Invite i = invite.get();
                        // Checked again here: an alt can say /invitedby on mobile data, then play at home.
                        if (sameNetwork(uuid, i.inviter())) {
                            store.block(uuid);
                            continue;
                        }
                        if (!store.markRewarded(uuid, now)) {
                            continue;
                        }
                        bot.send("invite_reward", Map.of("name", i.inviteeName(), "inviter", i.inviterName()));
                        Bukkit.getScheduler().runTask(plugin, () -> payInvitee(i, s));
                    }
                }
                for (UUID uuid : online) {
                    List<String> friends = store.takeInviterRewards(uuid);
                    List<InviteRules.Milestone> due = store.takeMilestones(uuid, s.milestones());
                    if (!friends.isEmpty() || !due.isEmpty()) {
                        int count = store.rewardedCount(uuid);
                        Bukkit.getScheduler().runTask(plugin, () -> payInviter(uuid, friends, due, count, s));
                    }
                }
                board.accept(standings(s, now));
                finishRace(s.race(), now);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Invite rewards check failed", e);
            }
        });
    }

    private boolean sameNetwork(UUID a, UUID b) throws Exception {
        return guard.altsOf(a).stream().anyMatch(x -> x.uuid().equals(b));
    }

    /** The race while it's running, otherwise everyone this season. */
    private List<InviteRules.Standing> standings(Settings s, Instant now) throws Exception {
        boolean racing = s.race() != null && s.race().running(now);
        return store.standings(racing ? s.race().start() : Instant.EPOCH, racing ? s.race().end() : now.plusSeconds(1), TOP);
    }

    /** Once the race is over: picks the winner, saves it, then gives the prize. Runs off the main thread. */
    private void finishRace(InviteRules.Race race, Instant now) throws Exception {
        if (race == null || !race.over(now) || store.winnerOf(race.id()).isPresent()) {
            return;
        }
        List<InviteRules.Standing> standings = store.standings(race.start(), race.end(), 100);
        Bukkit.getScheduler().runTask(plugin, () -> {
            Optional<InviteRules.Standing> winner = InviteRules.winner(standings, race.exclude(),
                    uuid -> Bukkit.getOfflinePlayer(uuid).isBanned());
            if (winner.isEmpty()) {
                if (!noWinnerLogged.equals(race.id())) {
                    noWinnerLogged = race.id();
                    plugin.getLogger().info("The invite race is over, but nobody could win it.");
                }
                return;
            }
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                try {
                    if (store.recordWinner(race.id(), winner.get(), now)) {
                        Bukkit.getScheduler().runTask(plugin, () -> crown(winner.get(), race));
                    }
                } catch (Exception e) {
                    plugin.getLogger().log(Level.WARNING, "Could not save the invite race winner", e);
                }
            });
        });
    }

    private void crown(InviteRules.Standing winner, InviteRules.Race race) {
        String name = Bukkit.getOfflinePlayer(winner.uuid()).getName();
        if (name == null) {
            name = winner.name();
        }
        plugin.getLogger().info("Invite race won by " + name + " with " + winner.invites() + " invites. Prize: " + race.prize());
        run(race.commands(), name);
        Bukkit.broadcast(Component.text("🏆 " + name + " won the invite race with " + friends(winner.invites())
                + " and gets " + race.prize() + "!", NamedTextColor.GOLD));
        bot.send("invite_race_won", Map.of("name", name, "invites", winner.invites(), "prize", race.prize()));
    }

    private static String friends(int count) {
        return count + (count == 1 ? " friend" : " friends");
    }

    private void payInvitee(InviteStore.Invite invite, Settings s) {
        run(s.inviteeCommands(), invite.inviteeName());
        Player player = Bukkit.getPlayer(invite.invitee());
        if (player != null) {
            player.sendMessage(Component.text("✔ 2 hours played! ", NamedTextColor.GREEN, TextDecoration.BOLD)
                    .append(Component.text("Your invite reward is in, and it counts for " + invite.inviterName() + " too.", NamedTextColor.GRAY)
                            .decoration(TextDecoration.BOLD, false)));
        }
        Bukkit.broadcast(Component.text("🤝 " + invite.inviterName() + " brought " + invite.inviteeName()
                + " to Veto! Invite a friend: they type /invitedby <your name>.", NamedTextColor.AQUA));
    }

    private void payInviter(UUID inviter, List<String> friends, List<InviteRules.Milestone> due, int count, Settings s) {
        Player player = Bukkit.getPlayer(inviter);
        // If they logged off in the second between the check and now, Essentials still pays by name.
        String name = player != null ? player.getName() : Bukkit.getOfflinePlayer(inviter).getName();
        if (name == null) {
            return;
        }
        for (InviteRules.Milestone milestone : due) {
            run(milestone.commands(), name);
        }
        if (player == null) {
            return;
        }
        if (!friends.isEmpty()) {
            player.sendMessage(Component.text("✔ Your invite counted! ", NamedTextColor.GREEN, TextDecoration.BOLD)
                    .append(Component.text(String.join(", ", friends) + " played " + hours(s.requiredMinutes())
                            + ". You've brought " + friends(count) + ".", NamedTextColor.GRAY)
                            .decoration(TextDecoration.BOLD, false)));
        }
        for (InviteRules.Milestone milestone : due) {
            player.sendMessage(Component.text(" " + milestone.reward() + " for bringing " + friends(milestone.invites()) + ".",
                    NamedTextColor.GREEN));
        }
        InviteRules.next(count, s.milestones()).ifPresent(next -> player.sendMessage(
                Component.text(" Next: " + next.reward() + " at " + friends(next.invites()) + ".", NamedTextColor.GRAY)));
    }

    private void run(List<String> templates, String name) {
        if (!name.matches("[A-Za-z0-9_]{1,16}")) {
            return;
        }
        for (String template : templates) {
            try {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), template.replace("%player%", name));
            } catch (RuntimeException e) {
                plugin.getLogger().warning("Invite reward command failed: " + template + " (" + e.getMessage() + ")");
            }
        }
    }

    // ---- /invitedby <name> and /invites ---------------------------------------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Players only.");
            return true;
        }
        Settings s = settings.get();
        if (!s.enabled()) {
            player.sendMessage(Component.text("Invite rewards are off right now.", NamedTextColor.GRAY));
            return true;
        }
        if (command.getName().equalsIgnoreCase("invites")) {
            if (args.length == 1 && args[0].equalsIgnoreCase("top")) {
                showTop(player, s);
            } else {
                showInvites(player, s);
            }
            return true;
        }
        if (args.length != 1 || !args[0].matches("[A-Za-z0-9_]{1,16}")) {
            player.sendMessage(Component.text("Usage: /invitedby <name of the friend who invited you>", NamedTextColor.GRAY));
            return true;
        }
        OfflinePlayer inviter = Bukkit.getOfflinePlayerIfCached(args[0]);
        boolean known = inviter != null && inviter.getName() != null && (inviter.isOnline() || inviter.hasPlayedBefore());
        UUID inviterId = known ? inviter.getUniqueId() : null;
        String inviterName = known ? inviter.getName() : args[0];
        int played = InviteRules.minutes(player.getStatistic(Statistic.PLAY_ONE_MINUTE));
        UUID me = player.getUniqueId();
        String myName = player.getName();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String reply;
            boolean ok = false;
            try {
                boolean already = store.of(me).isPresent();
                boolean sameNetwork = inviterId != null && sameNetwork(me, inviterId);
                int rewarded = inviterId == null ? 0 : store.rewardedCount(inviterId);
                InviteRules.Problem problem = InviteRules.check(new InviteRules.Check(played, s.claimWithinMinutes(),
                        me.equals(inviterId), inviterId != null, already, sameNetwork, rewarded, s.maxPerInviter()));
                reply = switch (problem) {
                    case ALREADY_INVITED -> "You've already said who invited you.";
                    case TOO_LATE -> "Too late: /invitedby only works in your first " + s.claimWithinMinutes() + " minutes.";
                    case SELF -> "Nice try.";
                    case UNKNOWN_INVITER -> inviterName + " has never played on Veto. Check the spelling.";
                    case SAME_NETWORK -> "Invites from the same home network don't count, sorry.";
                    case INVITER_FULL -> inviterName + " has already had " + s.maxPerInviter() + " invite rewards this season.";
                    case NONE -> null;
                };
                if (reply == null) {
                    store.add(me, myName, inviterId, inviterName, clock.instant());
                    ok = true;
                    reply = "Saved! Play " + hours(s.requiredMinutes()) + " to get your reward. It counts as an invite for " + inviterName + " too.";
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not save an invite", e);
                reply = "Something went wrong. Try again in a minute.";
            }
            String text = reply;
            boolean good = ok;
            Bukkit.getScheduler().runTask(plugin, () -> player.sendMessage(
                    Component.text(text, good ? NamedTextColor.GREEN : NamedTextColor.RED)));
        });
        return true;
    }

    private void showInvites(Player player, Settings s) {
        UUID me = player.getUniqueId();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                List<InviteStore.Invite> list = store.invitedBy(me);
                int count = store.rewardedCount(me);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    player.sendMessage(Component.text("Your invites", NamedTextColor.AQUA, TextDecoration.BOLD));
                    player.sendMessage(Component.text("New players type /invitedby " + player.getName()
                            + " in their first hour. It counts after " + hours(s.requiredMinutes()) + " of play.",
                            NamedTextColor.GRAY));
                    for (InviteRules.Milestone m : s.milestones()) {
                        boolean done = count >= m.invites();
                        player.sendMessage(Component.text(" " + (done ? "✔ " : "○ ") + friends(m.invites()) + ": " + m.reward(),
                                done ? NamedTextColor.GREEN : NamedTextColor.GRAY));
                    }
                    if (s.race() != null && !s.race().over(clock.instant())) {
                        player.sendMessage(Component.text("Top inviter wins " + s.race().prize() + ": /invites top", NamedTextColor.GOLD));
                    }
                    if (list.isEmpty()) {
                        player.sendMessage(Component.text("Nobody yet. Bring a friend!", NamedTextColor.GRAY));
                    }
                    for (InviteStore.Invite i : list) {
                        boolean done = i.rewardedAt() != null;
                        player.sendMessage(Component.text(" " + (done ? "✔ " : "⌛ ") + i.inviteeName(),
                                done ? NamedTextColor.GREEN : NamedTextColor.YELLOW)
                                .append(Component.text(done ? " counted" : i.blocked() ? " same home network, doesn't count"
                                        : " still playing their first hours", NamedTextColor.GRAY)));
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not list invites", e);
            }
        });
    }

    /** /invites top: the race while it's on, the whole season after. */
    private void showTop(Player player, Settings s) {
        Instant now = clock.instant();
        InviteRules.Race race = s.race();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                List<InviteRules.Standing> top = standings(s, now);
                Optional<InviteRules.Standing> winner = race != null && race.over(now) ? store.winnerOf(race.id()) : Optional.empty();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    boolean racing = race != null && race.running(now);
                    player.sendMessage(Component.text(racing ? "Top inviters: the race" : "Top inviters", NamedTextColor.AQUA, TextDecoration.BOLD));
                    if (race != null && !race.over(now)) {
                        Duration left = Duration.between(now, racing ? race.end() : race.start());
                        player.sendMessage(Component.text("#1 wins " + race.prize() + ". " + (racing ? "Ends in " : "Starts in ")
                                + (left.toDays() > 0 ? left.toDays() + "d " : "") + left.toHoursPart() + "h " + left.toMinutesPart() + "m.",
                                NamedTextColor.GOLD));
                    }
                    winner.ifPresent(w -> player.sendMessage(Component.text("🏆 Race winner: " + w.name() + " with "
                            + friends(w.invites()), NamedTextColor.GOLD)));
                    if (top.isEmpty()) {
                        player.sendMessage(Component.text("Nobody yet. Bring a friend and take #1!", NamedTextColor.GRAY));
                    }
                    for (int i = 0; i < top.size(); i++) {
                        InviteRules.Standing row = top.get(i);
                        boolean me = row.uuid().equals(player.getUniqueId());
                        player.sendMessage(Component.text(" #" + (i + 1) + " " + row.name() + " · " + friends(row.invites()),
                                me ? NamedTextColor.GREEN : NamedTextColor.WHITE));
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not show the top inviters", e);
            }
        });
    }

    private static String hours(int minutes) {
        return minutes % 60 == 0 ? (minutes / 60) + (minutes == 60 ? " hour" : " hours") : minutes + " minutes";
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("invitedby") && args.length == 1) {
            String prefix = args[0].toLowerCase(java.util.Locale.ROOT);
            return Bukkit.getOnlinePlayers().stream().map(Player::getName)
                    .filter(n -> !n.equals(sender.getName()) && n.toLowerCase(java.util.Locale.ROOT).startsWith(prefix)).toList();
        }
        if (command.getName().equalsIgnoreCase("invites") && args.length == 1
                && "top".startsWith(args[0].toLowerCase(java.util.Locale.ROOT))) {
            return List.of("top");
        }
        return List.of();
    }
}
