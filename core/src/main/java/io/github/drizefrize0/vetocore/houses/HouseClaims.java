package io.github.drizefrize0.vetocore.houses;

import java.lang.reflect.Method;
import java.util.function.Supplier;
import java.util.logging.Level;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockEvent;
import org.bukkit.event.player.PlayerBucketEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.plugin.Plugin;

/**
 * If the hub also has a GriefPrevention admin claim, that claim would stop renters from building even though
 * WorldGuard lets them. This tells GriefPrevention yes for renters and trusted players inside their room.
 * GriefPrevention isn't a build dependency, so its event is found by name.
 */
final class HouseClaims {

    private HouseClaims() {
    }

    static void hook(Plugin plugin, Houses houses) {
        Plugin gp = plugin.getServer().getPluginManager().getPlugin("GriefPrevention");
        if (gp == null || !gp.isEnabled()) {
            return;
        }
        try {
            Class<? extends Event> type = Class.forName("me.ryanhamshire.GriefPrevention.events.ClaimPermissionCheckEvent", false,
                    gp.getClass().getClassLoader()).asSubclass(Event.class);
            Method player = type.getMethod("getCheckedPlayer");
            Method cause = type.getMethod("getTriggeringEvent");
            Method deny = type.getMethod("setDenialReason", Supplier.class);
            plugin.getServer().getPluginManager().registerEvent(type, new Listener() { }, EventPriority.HIGH, (listener, event) -> {
                if (!type.isInstance(event)) {
                    return;
                }
                try {
                    if (player.invoke(event) instanceof Player p && mayBuild(houses, p, place((Event) cause.invoke(event), p))) {
                        deny.invoke(event, (Object) null);
                    }
                } catch (ReflectiveOperationException e) {
                    plugin.getLogger().log(Level.WARNING, "GriefPrevention check for a house failed", e);
                }
            }, plugin);
        } catch (ReflectiveOperationException | LinkageError e) {
            plugin.getLogger().log(Level.WARNING, "This GriefPrevention has no permission event. If the hub is inside an admin claim,"
                    + " renters can't build: delete that claim (WorldGuard protects the hub).", e);
        }
    }

    private static Location place(Event cause, Player player) {
        if (cause instanceof BlockEvent e) {
            return e.getBlock().getLocation();
        }
        if (cause instanceof PlayerInteractEvent e && e.getClickedBlock() != null) {
            return e.getClickedBlock().getLocation();
        }
        return cause instanceof PlayerBucketEvent e ? e.getBlock().getLocation() : player.getLocation();
    }

    private static boolean mayBuild(Houses houses, Player player, Location at) {
        HouseSpec h = houses.at(at);
        Rental r = h == null || !houses.inRoom(h, at) ? null : houses.rental(h.id());
        return r != null && r.canBuild(player.getUniqueId());
    }
}
