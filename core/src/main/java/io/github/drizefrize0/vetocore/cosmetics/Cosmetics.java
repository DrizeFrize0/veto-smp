package io.github.drizefrize0.vetocore.cosmetics;

import io.github.drizefrize0.vetocore.cosmetics.CosmeticRules.Def;
import io.github.drizefrize0.vetocore.cosmetics.CosmeticRules.Kind;
import io.github.drizefrize0.vetocore.economy.Money;
import io.github.drizefrize0.vetocore.menu.Menu;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffectType;
import org.jetbrains.annotations.NotNull;

/**
 * /cosmetics: the cosmetic shop. Click once to see the price, again within 5 seconds to buy.
 * Owned trails, colours and tags switch on and off for free. Hats are items you wear (buy again if lost).
 */
public final class Cosmetics implements TabExecutor, Listener {

    private static final long CONFIRM_MS = 5000;

    private final Plugin plugin;
    private final CosmeticStore store;
    private final Supplier<List<Def>> defs;
    private final BooleanSupplier enabled;
    private final BooleanSupplier packBackgrounds;
    private final NamespacedKey hatKey;
    private final Map<UUID, Particle> trails = new ConcurrentHashMap<>();
    private final Map<UUID, Location> lastSpot = new ConcurrentHashMap<>();
    private final Map<UUID, String> pending = new ConcurrentHashMap<>();
    private final Map<UUID, Long> pendingAt = new ConcurrentHashMap<>();
    private final Supplier<Map<String, String>> earnedTags;

    public Cosmetics(Plugin plugin, CosmeticStore store, Supplier<List<Def>> defs, BooleanSupplier enabled,
                     BooleanSupplier packBackgrounds, Supplier<Map<String, String>> earnedTags) {
        this.earnedTags = earnedTags;
        this.plugin = plugin;
        this.store = store;
        this.defs = defs;
        this.enabled = enabled;
        this.packBackgrounds = packBackgrounds;
        this.hatKey = new NamespacedKey(plugin, "hat");
        Bukkit.getScheduler().runTaskTimer(plugin, this::drawTrails, 40L, 3L);
        Bukkit.getOnlinePlayers().forEach(this::loadTrail); // after /reload
    }

    // ------------------------------------------------------------------ trails

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        loadTrail(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        trails.remove(id);
        lastSpot.remove(id);
        pending.remove(id);
        pendingAt.remove(id);
    }

    private void loadTrail(Player player) {
        try {
            String id = store.active(player.getUniqueId()).get(Kind.TRAIL);
            Def def = id == null ? null : find(Kind.TRAIL, id);
            Particle particle = def == null ? null : particle(def);
            if (particle == null) {
                trails.remove(player.getUniqueId());
            } else {
                trails.put(player.getUniqueId(), particle);
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Cosmetics: could not load " + player.getName(), e);
        }
    }

    private void drawTrails() {
        if (!enabled.getAsBoolean()) {
            return;
        }
        for (Map.Entry<UUID, Particle> e : trails.entrySet()) {
            Player player = Bukkit.getPlayer(e.getKey());
            if (player == null || player.getGameMode() == GameMode.SPECTATOR
                    || player.hasPotionEffect(PotionEffectType.INVISIBILITY)) {
                continue;
            }
            Location here = player.getLocation();
            Location before = lastSpot.put(e.getKey(), here);
            if (before == null || before.getWorld() != here.getWorld() || before.distanceSquared(here) < 0.01) {
                continue; // only while moving
            }
            here.getWorld().spawnParticle(e.getValue(), here.clone().add(0, 0.15, 0), 2, 0.2, 0.05, 0.2, 0);
        }
    }

    private static Particle particle(Def def) {
        try {
            Particle p = Particle.valueOf(def.value().toUpperCase(Locale.ROOT));
            return p.getDataType() == Void.class ? p : null; // ones that need extra data (dust colour etc.) aren't supported
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ menus

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Players only.");
            return true;
        }
        if (!enabled.getAsBoolean()) {
            player.sendMessage(Component.text("The cosmetic shop is closed right now.", NamedTextColor.RED));
            return true;
        }
        openMain(player);
        return true;
    }

    private void openMain(Player player) {
        Menu menu = new Menu(3, "Cosmetics", packBackgrounds.getAsBoolean());
        category(menu, 10, Material.BLAZE_POWDER, Kind.TRAIL, "Particles behind you as you walk");
        category(menu, 12, Material.LIGHT_BLUE_DYE, Kind.COLOUR, "Colour your name in chat and tab");
        category(menu, 14, Material.NAME_TAG, Kind.TAG, "A tag after your name in chat");
        category(menu, 16, Material.LEATHER_HELMET, Kind.HAT, "Wear something nobody else has");
        menu.set(22, Material.BARRIER, "Close", List.of(), Player::closeInventory);
        menu.open(player);
    }

    private void category(Menu menu, int slot, Material icon, Kind kind, String lore) {
        menu.set(slot, icon, kind.title, List.of(lore, "", "Click to browse"), p -> openKind(p, kind));
    }

    private void openKind(Player player, Kind kind) {
        Set<String> owned;
        String active;
        try {
            owned = kind == Kind.HAT ? Set.of() : store.owned(player.getUniqueId(), kind);
            active = store.active(player.getUniqueId()).get(kind);
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Cosmetics: could not read " + player.getName(), e);
            player.sendMessage(Component.text("Something went wrong. Tell staff.", NamedTextColor.RED));
            return;
        }
        Menu menu = new Menu(6, kind.title, packBackgrounds.getAsBoolean());
        int slot = 0;
        for (Def def : defs.get()) {
            if (def.kind() != kind || slot >= 45) {
                continue;
            }
            boolean has = owned.contains(def.id());
            boolean on = def.id().equals(active);
            List<String> lore = new ArrayList<>();
            if (kind == Kind.TAG) {
                lore.add("Looks like: Name " + def.value());
            }
            if (kind == Kind.HAT) {
                lore.add("Goes on your head. Buy again if you lose it.");
                lore.add("Price: " + CosmeticRules.money(def.price()));
            } else if (on) {
                lore.add("✔ Switched on. Click to switch off.");
            } else if (has) {
                lore.add("Owned. Click to switch on.");
            } else if (howToEarn(def) != null) {
                lore.add("Not for sale. " + howToEarn(def));
            } else {
                lore.add("Price: " + CosmeticRules.money(def.price()));
                lore.add("Click to buy");
            }
            if (kind == Kind.HAT) {
                ItemStack hat = hat(def);
                ItemMeta meta = hat.getItemMeta();
                meta.lore(lore.stream().map(l -> (Component) Component.text(l, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)).toList());
                hat.setItemMeta(meta);
                menu.setItem(slot, hat, p -> click(p, def, false, false));
            } else {
                menu.set(slot, icon(def), def.name(), lore, p -> click(p, def, has, on));
            }
            slot++;
        }
        menu.set(49, Material.ARROW, "Back", List.of(), this::openMain);
        menu.open(player);
    }

    private static Material icon(Def def) {
        return switch (def.kind()) {
            case TRAIL -> Material.BLAZE_POWDER;
            case COLOUR -> Material.LIGHT_BLUE_DYE;
            case TAG -> Material.NAME_TAG;
            case HAT -> Material.PAPER;
        };
    }

    // ------------------------------------------------------------------ buying and switching

    private void click(Player player, Def def, boolean owned, boolean on) {
        if (owned) {
            setActive(player, def.kind(), on ? null : def);
            openKind(player, def.kind());
            return;
        }
        if (howToEarn(def) != null) {
            player.sendMessage(Component.text(def.name() + " can't be bought. " + howToEarn(def), NamedTextColor.YELLOW));
            return;
        }
        String key = def.kind() + ":" + def.id();
        long now = System.currentTimeMillis();
        Long at = pendingAt.get(player.getUniqueId());
        if (!key.equals(pending.get(player.getUniqueId())) || at == null || now - at > CONFIRM_MS) {
            pending.put(player.getUniqueId(), key);
            pendingAt.put(player.getUniqueId(), now);
            player.sendMessage(Component.text("Click " + def.name() + " again to buy it for " + CosmeticRules.money(def.price()) + ".",
                    NamedTextColor.YELLOW));
            return;
        }
        pending.remove(player.getUniqueId());
        pendingAt.remove(player.getUniqueId());
        buy(player, def);
    }

    /** How a tag that isn't for sale is earned, or null for everything in the shop. */
    private String howToEarn(Def def) {
        return def.kind() == Kind.TAG ? earnedTags.get().get(def.id()) : null;
    }

    /** Gives an earned tag and switches it on. Does nothing if the player has it or it isn't in config.yml. */
    public void grantTag(Player player, String id) {
        Def def = find(Kind.TAG, id);
        try {
            if (def == null || !store.add(player.getUniqueId(), Kind.TAG, id, System.currentTimeMillis())) {
                return;
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Cosmetics: could not give " + id + " to " + player.getName(), e);
            return;
        }
        player.sendMessage(Component.text("✨ You unlocked the chat tag " + def.value() + "! Switch it in /cosmetics.", NamedTextColor.LIGHT_PURPLE));
        setActive(player, Kind.TAG, def);
    }

    private void buy(Player player, Def def) {
        Money money = Money.find();
        if (money == null) {
            player.sendMessage(Component.text("The economy isn't running. Tell staff.", NamedTextColor.RED));
            return;
        }
        if (def.kind() == Kind.HAT && player.getInventory().firstEmpty() < 0) {
            player.sendMessage(Component.text("Make room in your inventory first.", NamedTextColor.RED));
            return;
        }
        if (!money.take(player, def.price())) {
            player.sendMessage(Component.text("You need " + CosmeticRules.money(def.price()) + ".", NamedTextColor.RED));
            return;
        }
        if (def.kind() == Kind.HAT) {
            player.getInventory().addItem(hat(def));
            player.sendMessage(Component.text("🎩 You bought " + def.name() + ". Put it on your head slot.", NamedTextColor.GREEN));
            player.closeInventory();
            return;
        }
        try {
            if (!store.add(player.getUniqueId(), def.kind(), def.id(), System.currentTimeMillis())) {
                money.give(player, def.price());
                player.sendMessage(Component.text("You already own that. You got your money back.", NamedTextColor.YELLOW));
                return;
            }
        } catch (SQLException e) {
            money.give(player, def.price());
            plugin.getLogger().log(Level.WARNING, "Cosmetics: purchase failed for " + player.getName(), e);
            player.sendMessage(Component.text("Something went wrong. You got your money back.", NamedTextColor.RED));
            return;
        }
        player.sendMessage(Component.text("✨ You bought " + def.name() + "!", NamedTextColor.GREEN));
        setActive(player, def.kind(), def);
        openKind(player, def.kind());
    }

    private void setActive(Player player, Kind kind, Def def) {
        try {
            store.setActive(player.getUniqueId(), kind, def == null ? null : def.id());
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Cosmetics: could not switch " + kind + " for " + player.getName(), e);
            return;
        }
        switch (kind) {
            case TRAIL -> loadTrail(player);
            case COLOUR, TAG -> {
                for (String cmd : CosmeticRules.luckPermsCommands(player.getName(), kind, def)) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
                }
            }
            case HAT -> { }
        }
        player.sendMessage(Component.text(def == null ? kind.title + ": off." : def.name() + " is on.", NamedTextColor.AQUA));
    }

    /** A wearable hat: paper drawn by the pack (vetosmp:hat_<id>) that goes in the head slot. */
    public ItemStack hat(Def def) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey("vetosmp", "hat_" + def.id()));
        EquippableComponent equippable = meta.getEquippable();
        equippable.setSlot(EquipmentSlot.HEAD);
        meta.setEquippable(equippable);
        meta.setMaxStackSize(1);
        meta.displayName(Component.text(def.name(), TextColor.color(0xBFE9FF), TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("Cosmetic hat · Veto SMP", NamedTextColor.DARK_AQUA).decoration(TextDecoration.ITALIC, false)));
        meta.getPersistentDataContainer().set(hatKey, PersistentDataType.STRING, def.id());
        item.setItemMeta(meta);
        return item;
    }

    private Def find(Kind kind, String id) {
        for (Def d : defs.get()) {
            if (d.kind() == kind && d.id().equals(id)) {
                return d;
            }
        }
        return null;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        return List.of();
    }
}
