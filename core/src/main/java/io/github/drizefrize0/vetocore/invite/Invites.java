package io.github.drizefrize0.vetocore.invite;

import io.github.drizefrize0.vetocore.bot.BotNotifier;
import io.github.drizefrize0.vetocore.guard.GuardStore;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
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
import org.bukkit.Statistic;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Invite rewards. A new player types /invitedby <friend> in their first hour. Once they've played
 * two hours, both get a reward. Same-network invites don't count (that's how alts would farm it).
 */
public final class Invites implements TabExecutor {

    public record Settings(boolean enabled, int claimWithinMinutes, int requiredMinutes, int maxPerInviter,
                           List<String> inviterCommands, List<String> inviteeCommands) {
    }

    private final Plugin plugin;
    private final InviteStore store;
    private final GuardStore guard;
    private final BotNotifier bot;
    private final Supplier<Settings> settings;
    private final Clock clock;

    public Invites(Plugin plugin, InviteStore store, GuardStore guard, BotNotifier bot, Supplier<Settings> settings, Clock clock) {
        this.plugin = plugin;
        this.store = store;
        this.guard = guard;
        this.bot = bot;
        this.settings = settings;
        this.clock = clock;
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
                    if (invite.isPresent() && invite.get().rewardedAt() == null && store.markRewarded(uuid, now)) {
                        InviteStore.Invite i = invite.get();
                        bot.send("invite_reward", Map.of("name", i.inviteeName(), "inviter", i.inviterName()));
                        Bukkit.getScheduler().runTask(plugin, () -> payInvitee(i, s));
                    }
                }
                for (UUID uuid : online) {
                    List<String> friends = store.takeInviterRewards(uuid);
                    if (!friends.isEmpty()) {
                        Bukkit.getScheduler().runTask(plugin, () -> payInviter(uuid, friends, s));
                    }
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Invite rewards check failed", e);
            }
        });
    }

    private void payInvitee(InviteStore.Invite invite, Settings s) {
        run(s.inviteeCommands(), invite.inviteeName());
        Player player = Bukkit.getPlayer(invite.invitee());
        if (player != null) {
            player.sendMessage(Component.text("✔ 2 hours played! ", NamedTextColor.GREEN, TextDecoration.BOLD)
                    .append(Component.text("Your invite reward is in. " + invite.inviterName() + " gets one too.", NamedTextColor.GRAY)
                            .decoration(TextDecoration.BOLD, false)));
        }
        Bukkit.broadcast(Component.text("🤝 " + invite.inviterName() + " brought " + invite.inviteeName()
                + " to Veto! Invite a friend: they type /invitedby <your name>.", NamedTextColor.AQUA));
    }

    private void payInviter(UUID inviter, List<String> friends, Settings s) {
        Player player = Bukkit.getPlayer(inviter);
        // If they logged off in the second between the check and now, Essentials still pays by name.
        String name = player != null ? player.getName() : Bukkit.getOfflinePlayer(inviter).getName();
        if (name == null) {
            return;
        }
        for (int i = 0; i < friends.size(); i++) {
            run(s.inviterCommands(), name);
        }
        if (player != null) {
            player.sendMessage(Component.text("✔ Invite reward! ", NamedTextColor.GREEN, TextDecoration.BOLD)
                    .append(Component.text(String.join(", ", friends) + " played 2 hours. Thanks for growing Veto.", NamedTextColor.GRAY)
                            .decoration(TextDecoration.BOLD, false)));
        }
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
            showInvites(player, s);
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
                boolean sameNetwork = inviterId != null
                        && guard.altsOf(me).stream().anyMatch(a -> a.uuid().equals(inviterId));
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
                    reply = "Saved! Play " + hours(s.requiredMinutes()) + " and you and " + inviterName + " both get a reward.";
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
                Bukkit.getScheduler().runTask(plugin, () -> {
                    player.sendMessage(Component.text("Your invites", NamedTextColor.AQUA, TextDecoration.BOLD));
                    player.sendMessage(Component.text("New players type /invitedby " + player.getName()
                            + " in their first hour. After " + hours(s.requiredMinutes()) + " of play you both get a reward.",
                            NamedTextColor.GRAY));
                    if (list.isEmpty()) {
                        player.sendMessage(Component.text("Nobody yet. Bring a friend!", NamedTextColor.GRAY));
                    }
                    for (InviteStore.Invite i : list) {
                        boolean done = i.rewardedAt() != null;
                        player.sendMessage(Component.text(" " + (done ? "✔ " : "⌛ ") + i.inviteeName(),
                                done ? NamedTextColor.GREEN : NamedTextColor.YELLOW)
                                .append(Component.text(done ? " rewarded" : " still playing their first hours", NamedTextColor.GRAY)));
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not list invites", e);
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
        return List.of();
    }
}
