package io.github.drizefrize0.vetocore.crates;

import io.github.drizefrize0.vetocore.founder.FounderWindow;
import io.github.drizefrize0.vetocore.menu.Menu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

/**
 * /crates: open crates with keys from voting and events.
 * /crate open <crate>: opens one if you have a key, else shows the prizes (the crates at spawn run it).
 * /crate give <player> <crate> [amount]: for console (vote rewards) and staff (event prizes).
 */
public final class Crates implements TabExecutor {

    private final Plugin plugin;
    private final CrateStore store;
    private final Supplier<Map<String, CrateRoll.Crate>> crates;
    private final BooleanSupplier packBackgrounds;

    public Crates(Plugin plugin, CrateStore store, Supplier<Map<String, CrateRoll.Crate>> crates, BooleanSupplier packBackgrounds) {
        this.plugin = plugin;
        this.store = store;
        this.crates = crates;
        this.packBackgrounds = packBackgrounds;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (args.length >= 3 && args[0].equalsIgnoreCase("give")) {
            if (!sender.hasPermission("vetocore.crates.give")) {
                sender.sendMessage(Component.text("You can't give keys.", NamedTextColor.RED));
                return true;
            }
            give(sender, args);
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Use: crate give <player> <crate> [amount]");
            return true;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("preview")) {
            CrateRoll.Crate c = crates.get().get(args[1].toLowerCase(Locale.ROOT));
            if (c != null) {
                preview(player, c);
            }
            return true;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("open")) {        // the crates at spawn run this
            CrateRoll.Crate c = crates.get().get(args[1].toLowerCase(Locale.ROOT));
            if (c != null) {
                open(player, c);
            }
            return true;
        }
        openKeys(player);
        return true;
    }

    private void give(CommandSender sender, String[] args) {
        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[1]);
        String crate = args[2].toLowerCase(Locale.ROOT);
        int amount;
        try {
            amount = args.length >= 4 ? Integer.parseInt(args[3]) : 1;
        } catch (NumberFormatException e) {
            amount = -1;
        }
        if (target == null || !crates.get().containsKey(crate) || amount < 1 || amount > 64) {
            sender.sendMessage(Component.text("Use: /crate give <player who has joined> <" + String.join("|", crates.get().keySet()) + "> [1-64]", NamedTextColor.RED));
            return;
        }
        int n = amount;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                store.give(target.getUniqueId(), crate, n);
                sender.sendMessage(Component.text("Gave " + target.getName() + " " + n + " " + crate + " key(s).", NamedTextColor.GREEN));
                Player online = target.getPlayer();
                if (online != null) {
                    online.sendMessage(Component.text("🔑 +" + n + " " + crates.get().get(crate).name() + " key" + (n == 1 ? "" : "s") + "! Open with /crates", NamedTextColor.GOLD));
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not give crate keys", e);
            }
        });
    }

    private void openKeys(Player player) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                Map<String, Integer> keys = store.keys(player.getUniqueId());
                Bukkit.getScheduler().runTask(plugin, () -> {
                    Menu menu = new Menu(3, "Crates", packBackgrounds.getAsBoolean());
                    int slot = 11;
                    for (CrateRoll.Crate c : crates.get().values()) {
                        int have = keys.getOrDefault(c.id(), 0);
                        Material icon = Material.matchMaterial(c.icon());
                        menu.set(slot, icon == null ? Material.CHEST : icon, c.name(),
                                List.of("Keys: " + have, "", have > 0 ? "Click to open one" : "Click to see the prizes",
                                        "Prizes: /crate preview " + c.id(), "Keys come from /vote and events"),
                                pl -> open(pl, c));
                        slot += 2;
                        if (slot > 15) {
                            break;
                        }
                    }
                    menu.open(player);
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not read crate keys", e);
            }
        });
    }

    private void preview(Player player, CrateRoll.Crate c) {
        Menu menu = new Menu(3, c.name() + " prizes", packBackgrounds.getAsBoolean());
        int slot = 0;
        for (CrateRoll.Reward r : c.rewards()) {
            if (slot >= 27) {
                break;
            }
            menu.set(slot++, Material.PAPER, r.name(), List.of("Chance: " + c.chance(r)), null);
        }
        menu.open(player);
    }

    private void open(Player player, CrateRoll.Crate c) {
        player.closeInventory();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                if (!store.take(player.getUniqueId(), c.id())) {
                    Bukkit.getScheduler().runTask(plugin, () -> preview(player, c));
                    return;
                }
                CrateRoll.Reward reward = CrateRoll.pick(c.rewards(), ThreadLocalRandom.current());
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!player.isOnline()) {
                        // Logged out mid-open: reward commands like "give" would miss them. Hand the key back.
                        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                            try {
                                store.give(player.getUniqueId(), c.id(), 1);
                            } catch (Exception e) {
                                plugin.getLogger().log(Level.WARNING, "Could not return a " + c.id() + " key to " + player.getName(), e);
                            }
                        });
                        return;
                    }
                    if (reward == null) {
                        player.sendMessage(Component.text("This crate is empty. Tell staff.", NamedTextColor.RED));
                        return;
                    }
                    for (String template : reward.commands()) {
                        try {
                            Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                                    FounderWindow.command(template, player.getName(), player.getUniqueId().toString()));
                        } catch (IllegalArgumentException e) {
                            plugin.getLogger().warning("Skipped crate reward for " + player.getName() + ": " + e.getMessage());
                        }
                    }
                    player.playSound(player.getLocation(), Sound.BLOCK_ENDER_CHEST_OPEN, 1f, 1.2f);
                    player.showTitle(net.kyori.adventure.title.Title.title(
                            Component.text(reward.name(), NamedTextColor.AQUA, TextDecoration.BOLD),
                            Component.text(c.name() + " · " + c.chance(reward), NamedTextColor.GRAY)));
                    player.sendMessage(Component.text("🎁 " + c.name() + ": you got ", NamedTextColor.GOLD)
                            .append(Component.text(reward.name(), NamedTextColor.WHITE, TextDecoration.BOLD)));
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Crate open failed for " + player.getName(), e);
            }
        });
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.add("open");
            out.add("preview");
            if (sender.hasPermission("vetocore.crates.give")) {
                out.add("give");
            }
        } else if ((args.length == 2 && (args[0].equalsIgnoreCase("preview") || args[0].equalsIgnoreCase("open"))) || (args.length == 3 && args[0].equalsIgnoreCase("give"))) {
            out.addAll(crates.get().keySet());
        }
        return out;
    }
}
