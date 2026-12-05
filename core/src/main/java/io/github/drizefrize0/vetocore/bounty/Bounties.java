package io.github.drizefrize0.vetocore.bounty;

import io.github.drizefrize0.vetocore.economy.Money;
import io.github.drizefrize0.vetocore.guard.GuardStore;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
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
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

/**
 * /bounty set <player> <amount>: put money on someone's head. Whoever kills them in PvP gets it all.
 * Money comes out of the setter's balance straight away (plus a small fee). Kills by an alt of the
 * target (shared IP) don't pay, so nobody can cash in on themselves.
 */
public final class Bounties implements TabExecutor, Listener {

    private final Plugin plugin;
    private final BountyStore store;
    private final GuardStore guard;
    private final Supplier<BountyRules.Settings> settings;
    private final Clock clock;
    /** Cached totals for the %vetocore_bounty% placeholder. */
    private final java.util.Map<UUID, Long> totals = new ConcurrentHashMap<>();

    public Bounties(Plugin plugin, BountyStore store, GuardStore guard, Supplier<BountyRules.Settings> settings, Clock clock) {
        this.plugin = plugin;
        this.store = store;
        this.guard = guard;
        this.settings = settings;
        this.clock = clock;
    }

    public long cachedTotal(UUID player) {
        return totals.getOrDefault(player, 0L);
    }

    private void refresh(UUID target) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                totals.put(target, store.total(target));
            } catch (Exception ignored) {
                // placeholder only
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(org.bukkit.event.player.PlayerJoinEvent event) {
        refresh(event.getPlayer().getUniqueId());
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        BountyRules.Settings s = settings.get();
        if (!s.enabled()) {
            sender.sendMessage(Component.text("Bounties are off right now.", NamedTextColor.GRAY));
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("list")) {
            list(sender);
            return true;
        }
        if (args[0].equalsIgnoreCase("set") || args[0].equalsIgnoreCase("add")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Players only.");
                return true;
            }
            if (args.length < 3) {
                player.sendMessage(Component.text("Use: /bounty set <player> <amount>", NamedTextColor.RED));
                return true;
            }
            set(player, args[1], args[2], s);
            return true;
        }
        // /bounty <player>
        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[0]);
        if (target == null) {
            sender.sendMessage(Component.text("Nobody called " + args[0] + " has played here.", NamedTextColor.RED));
            return true;
        }
        UUID id = target.getUniqueId();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                long total = store.total(id);
                sender.sendMessage(Component.text(total == 0 ? target.getName() + " has no bounty."
                        : "💀 " + target.getName() + " has a $" + total + " bounty.", NamedTextColor.GOLD));
            } catch (Exception e) {
                sender.sendMessage(Component.text("Couldn't read bounties. Try again.", NamedTextColor.RED));
            }
        });
        return true;
    }

    private void set(Player setter, String targetName, String amountText, BountyRules.Settings s) {
        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(targetName);
        if (target == null || target.getName() == null) {
            setter.sendMessage(Component.text("Nobody called " + targetName + " has played here.", NamedTextColor.RED));
            return;
        }
        if (target.getUniqueId().equals(setter.getUniqueId())) {
            setter.sendMessage(Component.text("You can't put a bounty on yourself.", NamedTextColor.RED));
            return;
        }
        long amount = BountyRules.parse(amountText);
        String problem = amount < 0 ? "That's not an amount. Example: /bounty set Steve 500" : BountyRules.checkAmount(amount, s);
        if (problem != null) {
            setter.sendMessage(Component.text(problem, NamedTextColor.RED));
            return;
        }
        Money money = Money.find();
        if (money == null) {
            setter.sendMessage(Component.text("The economy isn't running. Tell staff.", NamedTextColor.RED));
            return;
        }
        long cost = BountyRules.cost(amount, s);
        if (!money.take(setter, cost)) {
            setter.sendMessage(Component.text("You need $" + cost + " ($" + amount + " + " + s.feePercent() + "% fee).", NamedTextColor.RED));
            return;
        }
        UUID targetId = target.getUniqueId();
        String name = target.getName();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                store.add(targetId, name, setter.getUniqueId(), amount, clock.instant());
                long total = store.total(targetId);
                totals.put(targetId, total);
                Bukkit.getScheduler().runTask(plugin, () -> Bukkit.broadcast(
                        Component.text("💀 ", NamedTextColor.GOLD)
                                .append(Component.text(setter.getName(), NamedTextColor.WHITE))
                                .append(Component.text(" put $" + amount + " on ", NamedTextColor.GRAY))
                                .append(Component.text(name, NamedTextColor.RED, TextDecoration.BOLD))
                                .append(Component.text(". Total bounty: $" + total + ". Kill them in PvP to claim it.", NamedTextColor.GRAY))));
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not save bounty, refunding " + setter.getName(), e);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    money.give(setter, cost);
                    setter.sendMessage(Component.text("Something went wrong. You got your money back.", NamedTextColor.RED));
                });
            }
        });
    }

    private void list(CommandSender sender) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                List<BountyStore.Total> top = store.top(10);
                sender.sendMessage(Component.text("💀 Most wanted", NamedTextColor.GOLD, TextDecoration.BOLD));
                if (top.isEmpty()) {
                    sender.sendMessage(Component.text("No bounties. Start one: /bounty set <player> <amount>", NamedTextColor.GRAY));
                }
                int i = 1;
                for (BountyStore.Total t : top) {
                    sender.sendMessage(Component.text(" " + i++ + ". ", NamedTextColor.GRAY)
                            .append(Component.text(t.name(), NamedTextColor.WHITE))
                            .append(Component.text(" $" + t.amount(), NamedTextColor.GOLD)));
                }
            } catch (Exception e) {
                sender.sendMessage(Component.text("Couldn't read bounties. Try again.", NamedTextColor.RED));
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.getUniqueId().equals(victim.getUniqueId()) || !settings.get().enabled()) {
            return;
        }
        UUID victimId = victim.getUniqueId();
        UUID killerId = killer.getUniqueId();
        String victimName = victim.getName();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                if (store.total(victimId) == 0) {
                    return;
                }
                if (guard.altsOf(victimId).stream().anyMatch(a -> a.uuid().equals(killerId))) {
                    plugin.getLogger().info("Bounty on " + victimName + " not paid to " + killer.getName() + ": same IP");
                    return;
                }
                long amount = store.claim(victimId);
                totals.remove(victimId);
                if (amount <= 0) {
                    return;
                }
                Bukkit.getScheduler().runTask(plugin, () -> {
                    Money money = Money.find();
                    if (money == null || !money.give(killer, amount)) {
                        plugin.getLogger().warning("Could not pay bounty $" + amount + " to " + killer.getName() + ". Pay by hand.");
                        return;
                    }
                    Bukkit.broadcast(Component.text("💀 ", NamedTextColor.GOLD)
                            .append(Component.text(killer.getName(), NamedTextColor.WHITE, TextDecoration.BOLD))
                            .append(Component.text(" claimed the $" + amount + " bounty on ", NamedTextColor.GRAY))
                            .append(Component.text(victimName, NamedTextColor.RED))
                            .append(Component.text("!", NamedTextColor.GRAY)));
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Bounty claim failed for " + victimName, e);
            }
        });
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String o : List.of("set", "list")) {
                if (o.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    out.add(o);
                }
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("set")) {
            Bukkit.getOnlinePlayers().forEach(p -> {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) {
                    out.add(p.getName());
                }
            });
        }
        return out;
    }
}
