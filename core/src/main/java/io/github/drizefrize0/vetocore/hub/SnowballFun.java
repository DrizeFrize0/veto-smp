package io.github.drizefrize0.vetocore.hub;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.util.Vector;

/**
 * Snowball fights at the hub: a snowball that hits a player near the hub knocks them back a little,
 * with a puff of snow. No damage, and it works even though PvP is off at spawn. Only Mayor's Square has it
 * (hub.snowball-fights): the Frost Vault has crates where the fight was.
 */
public final class SnowballFun implements Listener {

    private final Supplier<Location> center;
    private final Supplier<Integer> radius;

    private final BooleanSupplier enabled;

    public SnowballFun(Supplier<Location> center, Supplier<Integer> radius, BooleanSupplier enabled) {
        this.enabled = enabled;
        this.center = center;
        this.radius = radius;
    }

    @EventHandler
    public void onHit(ProjectileHitEvent event) {
        if (!enabled.getAsBoolean() || !(event.getEntity() instanceof Snowball ball) || !(event.getHitEntity() instanceof Player hit)
                || !(ball.getShooter() instanceof Player)) {
            return;
        }
        Location hub = center.get();
        if (hub == null || hub.getWorld() != hit.getWorld()
                || hit.getLocation().distanceSquared(hub) > (double) radius.get() * radius.get()) {
            return;
        }
        Vector push = ball.getVelocity().clone().setY(0);
        if (push.lengthSquared() < 1e-4) {
            return;
        }
        hit.setVelocity(hit.getVelocity().add(push.normalize().multiply(0.45).setY(0.28)));
        hit.getWorld().spawnParticle(Particle.SNOWFLAKE, hit.getLocation().add(0, 1.2, 0), 18, 0.3, 0.4, 0.3, 0.02);
        hit.getWorld().playSound(hit.getLocation(), Sound.BLOCK_SNOW_BREAK, 0.8f, 1.2f);
    }
}
