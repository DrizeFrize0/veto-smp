package io.github.drizefrize0.vetocore.town;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.data.Ageable;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/**
 * What the monthly rules actually do in game. A rule in config.yml names one of these as its "effect".
 * Rules without an effect run their start/end commands instead, or are enforced by staff.
 */
public final class RuleEffects implements Listener {

    // Bad rules
    public static final String NO_FOOD_REGEN = "no_food_regen";
    public static final String DOUBLE_HUNGER = "double_hunger";
    public static final String NO_ENDER_PEARLS = "no_ender_pearls";
    public static final String NO_ELYTRA = "no_elytra";
    public static final String FRAGILE_TOOLS = "fragile_tools";
    public static final String STRONG_MOBS = "strong_mobs";
    public static final String HEAVY_FALLS = "heavy_falls";
    public static final String HALF_XP = "half_xp";
    public static final String NO_SLEEPING = "no_sleeping";
    public static final String MOB_SWARM = "mob_swarm";
    // Good rules
    public static final String DOUBLE_XP = "double_xp";
    public static final String DOUBLE_ORE = "double_ore";
    public static final String DOUBLE_CROPS = "double_crops";
    public static final String DOUBLE_MOB_DROPS = "double_mob_drops";
    public static final String KEEP_INVENTORY = "keep_inventory";
    public static final String FISHING_FRENZY = "fishing_frenzy";
    public static final String NO_PHANTOMS = "no_phantoms";
    public static final String TOUGH_TOOLS = "tough_tools";
    public static final String SOFT_FALLS = "soft_falls";
    public static final String TAX_FREE_AH = "tax_free_ah";

    public static final List<String> ALL = List.of(NO_FOOD_REGEN, DOUBLE_HUNGER, NO_ENDER_PEARLS, NO_ELYTRA, FRAGILE_TOOLS,
            STRONG_MOBS, HEAVY_FALLS, HALF_XP, NO_SLEEPING, MOB_SWARM, DOUBLE_XP, DOUBLE_ORE, DOUBLE_CROPS, DOUBLE_MOB_DROPS,
            KEEP_INVENTORY, FISHING_FRENZY, NO_PHANTOMS, TOUGH_TOOLS, SOFT_FALLS, TAX_FREE_AH);

    private static final Set<Material> CROPS = Set.of(Material.WHEAT, Material.CARROTS, Material.POTATOES, Material.BEETROOTS,
            Material.NETHER_WART, Material.COCOA);

    private final Plugin plugin;
    private final Supplier<Set<String>> active;

    public RuleEffects(Plugin plugin, Supplier<Set<String>> active) {
        this.plugin = plugin;
        this.active = active;
    }

    private boolean on(String effect) {
        return active.get().contains(effect);
    }

    @EventHandler(ignoreCancelled = true)
    public void regen(EntityRegainHealthEvent e) {
        if (e.getEntity() instanceof Player && e.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED && on(NO_FOOD_REGEN)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void hunger(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && on(DOUBLE_HUNGER)) {
            int lost = p.getFoodLevel() - e.getFoodLevel();
            if (lost > 0) {
                e.setFoodLevel(Math.max(0, e.getFoodLevel() - lost));
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void pearl(ProjectileLaunchEvent e) {
        if (e.getEntity() instanceof EnderPearl && e.getEntity().getShooter() instanceof Player p && on(NO_ENDER_PEARLS)) {
            e.setCancelled(true);
            p.sendActionBar(Component.text("Ender pearls are banned this month (town rule).", NamedTextColor.RED));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void glide(EntityToggleGlideEvent e) {
        if (e.isGliding() && e.getEntity() instanceof Player p && on(NO_ELYTRA)) {
            e.setCancelled(true);
            p.sendActionBar(Component.text("Elytras are grounded this month (town rule).", NamedTextColor.RED));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void durability(PlayerItemDamageEvent e) {
        if (on(FRAGILE_TOOLS)) {
            e.setDamage(e.getDamage() * 2);
        }
        if (on(TOUGH_TOOLS) && ThreadLocalRandom.current().nextBoolean()) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void mobHits(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player) || !on(STRONG_MOBS)) {
            return;
        }
        Object attacker = e.getDamager() instanceof Projectile pr ? pr.getShooter() : e.getDamager();
        if (attacker instanceof Monster) {
            e.setDamage(e.getDamage() * 1.5);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void falls(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player) || e.getCause() != EntityDamageEvent.DamageCause.FALL) {
            return;
        }
        if (on(HEAVY_FALLS)) {
            e.setDamage(e.getDamage() * 2);
        }
        if (on(SOFT_FALLS)) {
            e.setDamage(e.getDamage() / 2);
        }
    }

    @EventHandler
    public void xp(PlayerExpChangeEvent e) {
        int amount = e.getAmount();
        if (on(DOUBLE_XP)) {
            amount *= 2;
        }
        if (on(HALF_XP)) {
            amount = amount / 2 + (amount % 2 == 1 && ThreadLocalRandom.current().nextBoolean() ? 1 : 0);
        }
        e.setAmount(amount);
    }

    @EventHandler(ignoreCancelled = true)
    public void bed(PlayerBedEnterEvent e) {
        if (on(NO_SLEEPING)) {
            e.setCancelled(true);
            e.getPlayer().sendActionBar(Component.text("Nobody sleeps this month (town rule). Survive the night!", NamedTextColor.RED));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void spawn(CreatureSpawnEvent e) {
        if (e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL) {
            return;
        }
        if (e.getEntityType() == EntityType.PHANTOM && on(NO_PHANTOMS)) {
            e.setCancelled(true);
            return;
        }
        if (e.getEntity() instanceof Monster && on(MOB_SWARM) && ThreadLocalRandom.current().nextInt(4) == 0) {
            Location at = e.getLocation();
            EntityType type = e.getEntityType();
            // Next tick, and spawned with reason CUSTOM, so the copy can't copy itself.
            plugin.getServer().getScheduler().runTask(plugin, () -> at.getWorld().spawnEntity(at, type));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void blockDrops(BlockDropItemEvent e) {
        Material type = e.getBlockState().getType();
        boolean ore = type.name().endsWith("_ORE") || type == Material.ANCIENT_DEBRIS;
        if (ore && on(DOUBLE_ORE)) {
            ItemStack tool = e.getPlayer().getInventory().getItemInMainHand();
            if (!tool.containsEnchantment(Enchantment.SILK_TOUCH)) { // silk-touched ores could be placed and mined again
                duplicate(e.getItems(), e.getBlockState().getLocation());
            }
        } else if (e.getBlockState().getBlockData() instanceof Ageable crop && crop.getAge() == crop.getMaximumAge()
                && CROPS.contains(type) && on(DOUBLE_CROPS)) {
            duplicate(e.getItems(), e.getBlockState().getLocation());
        }
    }

    private static void duplicate(List<Item> items, Location at) {
        for (Item item : List.copyOf(items)) {
            at.getWorld().dropItemNaturally(at.clone().add(0.5, 0.5, 0.5), item.getItemStack().clone());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void mobDrops(EntityDeathEvent e) {
        LivingEntity dead = e.getEntity();
        if (dead instanceof Player || dead.getKiller() == null || !on(DOUBLE_MOB_DROPS)) {
            return;
        }
        List<ItemStack> copies = e.getDrops().stream().map(ItemStack::clone).toList();
        e.getDrops().addAll(copies);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void death(PlayerDeathEvent e) {
        if (on(KEEP_INVENTORY)) {
            e.setKeepInventory(true);
            e.getDrops().clear();
            e.setKeepLevel(true);
            e.setDroppedExp(0);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void fish(PlayerFishEvent e) {
        if (e.getState() == PlayerFishEvent.State.CAUGHT_FISH && e.getCaught() instanceof Item caught && on(FISHING_FRENZY)) {
            Player p = e.getPlayer();
            p.getWorld().dropItem(p.getLocation(), caught.getItemStack().clone());
        }
    }
}
