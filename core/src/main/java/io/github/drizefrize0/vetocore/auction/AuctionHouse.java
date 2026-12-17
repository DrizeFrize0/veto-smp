package io.github.drizefrize0.vetocore.auction;

import io.github.drizefrize0.vetocore.bounty.BountyRules;
import io.github.drizefrize0.vetocore.economy.Money;
import io.github.drizefrize0.vetocore.menu.Menu;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

/**
 * /ah: the auction house. /ah sell <price> lists the item in your hand for a few days.
 * Buying takes money first, then marks the listing sold in the database, then gives the item, so a
 * crash in between can lose a sale but never duplicate an item. Sellers are paid even when offline.
 */
public final class AuctionHouse implements TabExecutor {

    private static final int PER_PAGE = 45;

    private final Plugin plugin;
    private final AuctionStore store;
    private final Supplier<AuctionRules.Settings> settings;
    private final BooleanSupplier packBackgrounds;
    private final Clock clock;
    private java.util.function.LongConsumer onSale = price -> { };

    public AuctionHouse(Plugin plugin, AuctionStore store, Supplier<AuctionRules.Settings> settings,
                        BooleanSupplier packBackgrounds, Clock clock) {
        this.plugin = plugin;
        this.store = store;
        this.settings = settings;
        this.packBackgrounds = packBackgrounds;
        this.clock = clock;
    }

    /** Called on the main thread with the price of every sale (the mayor's tax share is paid from it). */
    public void onSale(java.util.function.LongConsumer onSale) {
        this.onSale = onSale;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, () -> {
            try {
                int n = store.expire(clock.instant());
                if (n > 0) {
                    plugin.getLogger().info("Auction house: " + n + " listing(s) expired and wait for their sellers.");
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not expire auction listings", e);
            }
        }, 20L * 60, 20L * 60 * 5);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Players only.");
            return true;
        }
        AuctionRules.Settings s = settings.get();
        if (!s.enabled()) {
            player.sendMessage(Component.text("The auction house is closed right now.", NamedTextColor.GRAY));
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("sell")) {
            if (args.length < 2) {
                player.sendMessage(Component.text("Hold the item, then: /ah sell <price>", NamedTextColor.RED));
                return true;
            }
            sell(player, args[1], s);
            return true;
        }
        if (args.length >= 1 && (args[0].equalsIgnoreCase("mine") || args[0].equalsIgnoreCase("collect"))) {
            openMine(player);
            return true;
        }
        openPage(player, 0);
        return true;
    }

    // ---- selling --------------------------------------------------------------------------

    private void sell(Player player, String priceText, AuctionRules.Settings s) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() == Material.AIR || hand.getAmount() == 0) {
            player.sendMessage(Component.text("Hold the item you want to sell.", NamedTextColor.RED));
            return;
        }
        long price = BountyRules.parse(priceText);
        String problem = price < 0 ? "That's not a price. Example: /ah sell 500" : AuctionRules.checkPrice(price, s);
        if (problem != null) {
            player.sendMessage(Component.text(problem, NamedTextColor.RED));
            return;
        }
        UUID uuid = player.getUniqueId();
        Instant now = clock.instant();
        ItemStack item = hand.clone();
        byte[] bytes = item.serializeAsBytes();
        // Take the item first (main thread), then save. If saving fails, give it back.
        player.getInventory().setItemInMainHand(null);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                if (store.countActiveBy(uuid, now) >= s.maxListings()) {
                    giveBack(player, item, "You already have " + s.maxListings() + " items for sale. /ah mine to manage them.");
                    return;
                }
                store.add(uuid, player.getName(), bytes, price, now, now.plus(Duration.ofHours(s.hours())));
                Bukkit.getScheduler().runTask(plugin, () -> player.sendMessage(
                        Component.text("✔ Listed " + item.getAmount() + "x " + pretty(item) + " for $" + price + ". ", NamedTextColor.GREEN)
                                .append(Component.text("You get $" + AuctionRules.payout(price, s) + " after " + s.taxPercent()
                                        + "% tax when it sells. Unsold items come back in " + s.hours() / 24 + " days: /ah mine", NamedTextColor.GRAY))));
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not list an item for " + player.getName(), e);
                giveBack(player, item, "Something went wrong. Your item is back.");
            }
        });
    }

    private void giveBack(Player player, ItemStack item, String message) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            player.getInventory().addItem(item).values().forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
            player.sendMessage(Component.text(message, NamedTextColor.RED));
        });
    }

    // ---- browsing and buying ---------------------------------------------------------------

    private void openPage(Player player, int page) {
        Instant now = clock.instant();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                int total = store.countActive(now);
                int pages = AuctionRules.pages(total, PER_PAGE);
                int p = Math.max(0, Math.min(page, pages - 1));
                List<AuctionStore.Listing> listings = store.active(now, p * PER_PAGE, PER_PAGE);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    Menu menu = new Menu(6, "Auction house " + (p + 1) + "/" + pages, packBackgrounds.getAsBoolean());
                    for (int i = 0; i < listings.size(); i++) {
                        AuctionStore.Listing l = listings.get(i);
                        ItemStack shown = display(l, List.of("Price: $" + l.price(), "Seller: " + l.sellerName(),
                                "Ends " + AuctionRules.timeLeft(l.expires(), now), "", "Click to buy"));
                        menu.setItem(i, shown, pl -> confirm(pl, l));
                    }
                    if (p > 0) {
                        menu.set(45, Material.ARROW, "Previous page", List.of(), pl -> openPage(pl, p - 1));
                    }
                    menu.set(49, Material.CHEST, "Your listings", List.of("Cancel listings and collect", "unsold items"), this::openMine);
                    menu.set(50, Material.BOOK, "How to sell", List.of("Hold an item and type", "/ah sell <price>"), null);
                    if (p < pages - 1) {
                        menu.set(53, Material.ARROW, "Next page", List.of(), pl -> openPage(pl, p + 1));
                    }
                    menu.open(player);
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not open the auction house", e);
            }
        });
    }

    private void confirm(Player player, AuctionStore.Listing l) {
        if (l.seller().equals(player.getUniqueId())) {
            openMine(player);
            return;
        }
        Menu menu = new Menu(3, "Buy for $" + l.price() + "?", packBackgrounds.getAsBoolean());
        menu.setItem(13, display(l, List.of("Price: $" + l.price(), "Seller: " + l.sellerName())), null);
        menu.set(11, Material.LIME_CONCRETE, "Buy", List.of("$" + l.price()), pl -> buy(pl, l.id()));
        menu.set(15, Material.RED_CONCRETE, "Cancel", List.of(), pl -> openPage(pl, 0));
        menu.open(player);
    }

    private void buy(Player buyer, long id) {
        buyer.closeInventory();
        Money money = Money.find();
        if (money == null) {
            buyer.sendMessage(Component.text("The economy isn't running. Tell staff.", NamedTextColor.RED));
            return;
        }
        Instant now = clock.instant();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                AuctionStore.Listing l = store.get(id);
                if (l == null || !store.buy(id, buyer.getUniqueId(), now)) {
                    Bukkit.getScheduler().runTask(plugin, () -> buyer.sendMessage(Component.text("Too late, that one's gone.", NamedTextColor.RED)));
                    return;
                }
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!buyer.isOnline()) {
                        // Logged out between the click and now: an offline inventory isn't saved, so they'd pay
                        // and lose the item. Put it back on sale instead.
                        putBack(id);
                        return;
                    }
                    if (!money.take(buyer, l.price())) {
                        putBack(id);
                        buyer.sendMessage(Component.text("You need $" + l.price() + ".", NamedTextColor.RED));
                        return;
                    }
                    ItemStack item = ItemStack.deserializeBytes(l.item());
                    buyer.getInventory().addItem(item).values().forEach(left -> buyer.getWorld().dropItem(buyer.getLocation(), left));
                    long payout = AuctionRules.payout(l.price(), settings.get());
                    OfflinePlayer seller = Bukkit.getOfflinePlayer(l.seller());
                    if (!money.give(seller, payout)) {
                        plugin.getLogger().warning("Could not pay $" + payout + " to " + l.sellerName() + " for listing " + id + ". Pay by hand.");
                    }
                    onSale.accept(l.price());
                    buyer.sendMessage(Component.text("✔ Bought " + item.getAmount() + "x " + pretty(item) + " for $" + l.price() + ".", NamedTextColor.GREEN));
                    Player online = seller.getPlayer();
                    if (online != null) {
                        online.sendMessage(Component.text("💰 " + buyer.getName() + " bought your " + pretty(item) + ". +$" + payout, NamedTextColor.GOLD));
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Auction purchase failed for " + buyer.getName(), e);
            }
        });
    }

    private void putBack(long id) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                store.unbuy(id);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not put listing " + id + " back on sale", e);
            }
        });
    }

    // ---- your listings -----------------------------------------------------------------------

    private void openMine(Player player) {
        UUID uuid = player.getUniqueId();
        Instant now = clock.instant();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                store.expire(now);
                List<AuctionStore.Listing> mine = store.mine(uuid);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    Menu menu = new Menu(6, "Your listings", packBackgrounds.getAsBoolean());
                    for (int i = 0; i < mine.size(); i++) {
                        AuctionStore.Listing l = mine.get(i);
                        boolean active = l.status().equals("active");
                        List<String> lore = new ArrayList<>(List.of("Price: $" + l.price()));
                        lore.add(active ? "For sale, ends " + AuctionRules.timeLeft(l.expires(), now) : "Didn't sell");
                        lore.add("");
                        lore.add(active ? "Click to cancel" : "Click to take it back");
                        menu.setItem(i, display(l, lore), pl -> {
                            if (active) {
                                cancel(pl, l.id());
                            } else {
                                collect(pl, l.id());
                            }
                        });
                    }
                    menu.set(49, Material.ARROW, "Back", List.of(), pl -> openPage(pl, 0));
                    menu.open(player);
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not open listings for " + player.getName(), e);
            }
        });
    }

    private void cancel(Player player, long id) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                store.cancel(id, player.getUniqueId());
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not cancel listing " + id, e);
            }
            Bukkit.getScheduler().runTask(plugin, () -> openMine(player));
        });
    }

    private void collect(Player player, long id) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                AuctionStore.Listing l = store.get(id);
                if (l != null && store.collect(id, player.getUniqueId())) {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (!player.isOnline()) {
                            uncollect(id); // logged out: keep it waiting in /ah mine instead of losing it
                            return;
                        }
                        ItemStack item = ItemStack.deserializeBytes(l.item());
                        player.getInventory().addItem(item).values().forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
                        openMine(player);
                    });
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not collect listing " + id, e);
            }
        });
    }

    private void uncollect(long id) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                store.uncollect(id);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not return listing " + id + " to its seller", e);
            }
        });
    }

    // ---- helpers ------------------------------------------------------------------------------

    private static ItemStack display(AuctionStore.Listing l, List<String> extra) {
        ItemStack item = ItemStack.deserializeBytes(l.item());
        ItemMeta meta = item.getItemMeta();
        List<Component> lore = new ArrayList<>(meta.hasLore() && meta.lore() != null ? meta.lore() : List.of());
        lore.add(Component.empty());
        for (String line : extra) {
            lore.add(Component.text(line, line.startsWith("Click") ? NamedTextColor.AQUA : NamedTextColor.GRAY)
                    .decoration(TextDecoration.ITALIC, false));
        }
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private static String pretty(ItemStack item) {
        String name = item.getType().name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        return args.length == 1 ? List.of("sell", "mine") : List.of();
    }
}
