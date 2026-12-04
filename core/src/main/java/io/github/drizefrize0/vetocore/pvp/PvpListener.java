package io.github.drizefrize0.vetocore.pvp;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.entity.AreaEffectCloudApplyEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;
import org.bukkit.projectiles.ProjectileSource;

/**
 * Applies {@link PvpRules} in the game: blocks hits (melee, arrows, tridents, potions, TNT, pets,
 * lava and fire placed next to someone) when either player has PvP off, tags fighters, blocks
 * teleport commands in combat and kills players who log out while tagged.
 */
public final class PvpListener implements Listener {

    /** How close (blocks) lava or fire can be placed to a protected player. */
    private static final double GRIEF_RADIUS = 4.0;

    private final Plugin plugin;
    private final PvpRules rules;
    private final PvpStore store;
    private final Supplier<List<String>> blockedCommands;
    private final Clock clock;
    private final Set<UUID> kicked = new HashSet<>();
    private final Set<UUID> wasTagged = new HashSet<>();

    public PvpListener(Plugin plugin, PvpRules rules, PvpStore store, Supplier<List<String>> blockedCommands,
                       Clock clock) {
        this.plugin = plugin;
        this.rules = rules;
        this.store = store;
        this.blockedCommands = blockedCommands;
        this.clock = clock;
        // Once a second: show the combat timer on the action bar, and say when it ends.
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    // ------------------------------------------------------------------ loading

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return;
        }
        try {
            store.get(event.getUniqueId()).ifPresent(on -> rules.load(event.getUniqueId(), on));
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Could not load PvP setting for " + event.getName(), e);
        }
    }

    // ------------------------------------------------------------------ hits

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = attacker(event.getDamager());
        if (attacker == null || attacker.equals(victim)) {
            return;
        }
        PvpRules.Verdict verdict = rules.check(attacker.getUniqueId(), victim.getUniqueId());
        if (verdict != PvpRules.Verdict.ALLOWED) {
            event.setCancelled(true);
            tellBlocked(attacker, victim, verdict);
            return;
        }
        rules.tag(attacker.getUniqueId(), victim.getUniqueId(), clock.instant());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSplash(PotionSplashEvent event) {
        ThrownPotion potion = event.getPotion();
        if (!(potion.getShooter() instanceof Player thrower) || !harmful(potion.getEffects())) {
            return;
        }
        for (LivingEntity entity : event.getAffectedEntities()) {
            if (entity instanceof Player target && !target.equals(thrower)
                    && rules.check(thrower.getUniqueId(), target.getUniqueId()) != PvpRules.Verdict.ALLOWED) {
                event.setIntensity(target, 0);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCloud(AreaEffectCloudApplyEvent event) {
        AreaEffectCloud cloud = event.getEntity();
        if (!(cloud.getSource() instanceof Player thrower)) {
            return;
        }
        PotionType base = cloud.getBasePotionType();
        boolean bad = harmful(cloud.getCustomEffects()) || (base != null && harmful(base.getPotionEffects()));
        if (!bad) {
            return;
        }
        event.getAffectedEntities().removeIf(entity -> entity instanceof Player target && !target.equals(thrower)
                && rules.check(thrower.getUniqueId(), target.getUniqueId()) != PvpRules.Verdict.ALLOWED);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLava(PlayerBucketEmptyEvent event) {
        if (event.getBucket() == Material.LAVA_BUCKET
                && nearProtected(event.getPlayer(), event.getBlock().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(Component.text("Too close to a player with PvP off.", NamedTextColor.RED));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        if (event.getPlayer() != null && nearProtected(event.getPlayer(), event.getBlock().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(Component.text("Too close to a player with PvP off.", NamedTextColor.RED));
        }
    }

    // ------------------------------------------------------------------ combat tag

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        Instant now = clock.instant();
        if (rules.isTagged(player.getUniqueId(), now)
                && PvpRules.isBlockedCommand(event.getMessage(), blockedCommands.get())) {
            event.setCancelled(true);
            player.sendMessage(Component.text("You're in combat for " + rules.tagSecondsLeft(player.getUniqueId(), now)
                    + "s more. No teleporting out of a fight.", NamedTextColor.RED));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        rules.untag(event.getPlayer().getUniqueId());
        wasTagged.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKick(PlayerKickEvent event) {
        // Kicked by staff, AFK kick or the anti-cheat: not the player's choice, so no combat-log death.
        kicked.add(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        boolean wasKicked = kicked.remove(uuid);
        if (!wasKicked && !Bukkit.isStopping() && rules.isTagged(uuid, clock.instant())) {
            player.setHealth(0.0); // drops their items where they stood, like rule 4.2 says
            Bukkit.broadcast(Component.text("⚔ " + player.getName() + " logged out in combat and died.",
                    NamedTextColor.RED));
            plugin.getLogger().info(player.getName() + " combat-logged");
        }
        rules.unload(uuid);
        wasTagged.remove(uuid);
    }

    private void tick() {
        Instant now = clock.instant();
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID uuid = player.getUniqueId();
            long left = rules.tagSecondsLeft(uuid, now);
            if (left > 0) {
                wasTagged.add(uuid);
                player.sendActionBar(Component.text("⚔ In combat: " + left + "s  (don't log out)",
                        NamedTextColor.RED));
            } else if (wasTagged.remove(uuid)) {
                player.sendActionBar(Component.text("You're out of combat.", NamedTextColor.GREEN));
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    /** The player really behind a hit: the shooter of an arrow, the owner of a wolf, whoever lit the TNT. */
    static Player attacker(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile) {
            ProjectileSource shooter = projectile.getShooter();
            return shooter instanceof Player player ? player : null;
        }
        if (damager instanceof TNTPrimed tnt) {
            return tnt.getSource() instanceof Player player ? player : null;
        }
        if (damager instanceof AreaEffectCloud cloud) {
            return cloud.getSource() instanceof Player player ? player : null;
        }
        if (damager instanceof Tameable pet && pet.isTamed()) {
            return pet.getOwner() instanceof Player player ? player : null;
        }
        return null;
    }

    private static boolean harmful(Collection<PotionEffect> effects) {
        for (PotionEffect effect : effects) {
            if (effect.getType().getEffectCategory() == PotionEffectType.Category.HARMFUL) {
                return true;
            }
        }
        return false;
    }

    private boolean nearProtected(Player actor, Location where) {
        for (Player other : where.getNearbyPlayers(GRIEF_RADIUS)) {
            if (!other.equals(actor)
                    && rules.check(actor.getUniqueId(), other.getUniqueId()) != PvpRules.Verdict.ALLOWED) {
                return true;
            }
        }
        return false;
    }

    private void tellBlocked(Player attacker, Player victim, PvpRules.Verdict verdict) {
        Component message = verdict == PvpRules.Verdict.ATTACKER_OFF
                ? Component.text("Your PvP is off. Turn it on with /pvp on.", NamedTextColor.RED)
                : Component.text(victim.getName() + " has PvP off.", NamedTextColor.RED);
        attacker.sendActionBar(message);
    }
}
