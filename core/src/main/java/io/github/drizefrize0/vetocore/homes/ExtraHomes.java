package io.github.drizefrize0.vetocore.homes;

import io.github.drizefrize0.vetocore.economy.Money;
import java.sql.SQLException;
import java.util.List;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

/**
 * /buyhome: buy one more home than your rank gives. The price doubles each time (a money sink).
 * Extras last the season (wipe.sh archives homes.db). The vh tier is re-checked on join and every
 * 5 minutes, so a rank-up adds to it.
 */
public final class ExtraHomes implements TabExecutor, Listener {

    private static final String NODE = "essentials.sethome.multiple.";

    private final Plugin plugin;
    private final HomeStore store;
    private final Supplier<HomeRules.Settings> settings;

    public ExtraHomes(Plugin plugin, HomeStore store, Supplier<HomeRules.Settings> settings) {
        this.plugin = plugin;
        this.store = store;
        this.settings = settings;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::sync), 20L * 60, 20L * 60 * 5);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                sync(player);
            }
        }, 40L);
    }

    private int rankHomes(Player player, HomeRules.Settings s) {
        return HomeRules.rankHomes(s, name -> player.hasPermission(NODE + name));
    }

    /** Gives the right vh tier and takes away the old one. Main thread. */
    void sync(Player player) {
        try {
            HomeStore.Row row = store.get(player.getUniqueId());
            if (row == null) {
                // First time this season: clear any tier left from last season.
                store.ensure(player.getUniqueId());
                for (int tier = 1; tier <= HomeRules.MAX_TIER; tier++) {
                    if (player.hasPermission(NODE + HomeRules.TIER_PREFIX + tier) && !player.isOp()) {
                        lp(player, "unset " + NODE + HomeRules.TIER_PREFIX + tier);
                    }
                }
                return;
            }
            int target = HomeRules.tier(rankHomes(player, settings.get()), row.bought());
            if (target == row.applied()) {
                return;
            }
            if (row.applied() > 0) {
                lp(player, "unset " + NODE + HomeRules.TIER_PREFIX + row.applied());
            }
            if (target > 0) {
                lp(player, "set " + NODE + HomeRules.TIER_PREFIX + target + " true");
            }
            store.setApplied(player.getUniqueId(), target);
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Extra homes: could not sync " + player.getName(), e);
        }
    }

    private static void lp(Player player, String rest) {
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "lp user " + player.getName() + " permission " + rest);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Players only.");
            return true;
        }
        HomeRules.Settings s = settings.get();
        if (!s.enabled()) {
            player.sendMessage(Component.text("Buying homes is off right now.", NamedTextColor.RED));
            return true;
        }
        try {
            HomeStore.Row row = store.get(player.getUniqueId());
            int bought = row == null ? 0 : row.bought();
            int base = rankHomes(player, s);
            long price = HomeRules.price(bought, s);
            if (price < 0) {
                player.sendMessage(Component.text("You've bought the most extra homes (" + s.maxExtra() + ") this season.", NamedTextColor.RED));
                return true;
            }
            boolean confirm = args.length >= 1 && args[0].equalsIgnoreCase("confirm");
            if (!confirm) {
                player.sendMessage(Component.text("Homes: " + base + " from your rank + " + bought + " bought.", NamedTextColor.AQUA));
                player.sendMessage(Component.text("Next home: $" + String.format("%,d", price) + " (the price doubles each time, resets each season). ",
                                NamedTextColor.GRAY)
                        .append(Component.text("[Buy]", NamedTextColor.GREEN, TextDecoration.BOLD)
                                .clickEvent(ClickEvent.runCommand("/buyhome confirm"))));
                return true;
            }
            Money money = Money.find();
            if (money == null) {
                player.sendMessage(Component.text("The economy isn't running. Tell staff.", NamedTextColor.RED));
                return true;
            }
            if (!money.take(player, price)) {
                player.sendMessage(Component.text("You need $" + String.format("%,d", price) + ".", NamedTextColor.RED));
                return true;
            }
            boolean added;
            try {
                added = store.buy(player.getUniqueId(), bought);
            } catch (SQLException e) {
                money.give(player, price); // never keep money for a home that wasn't saved
                throw e;
            }
            if (!added) {
                money.give(player, price);
                player.sendMessage(Component.text("That went through twice. You got your money back.", NamedTextColor.RED));
                return true;
            }
            sync(player);
            player.sendMessage(Component.text("🏠 You now have " + (base + bought + 1) + " homes. /sethome <name>", NamedTextColor.GREEN));
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Extra homes: purchase failed for " + player.getName(), e);
            player.sendMessage(Component.text("Something went wrong. Tell staff.", NamedTextColor.RED));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        return List.of();
    }
}
