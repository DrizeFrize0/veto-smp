package io.github.drizefrize0.vetocore.houses;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.plugin.Plugin;

/**
 * The rules inside a rented house that WorldGuard has no flag for: banned players stay out, the furniture that came
 * with the house drops nothing, and blocks that could break the walls (TNT, pistons, lava) can't be placed.
 */
final class HouseListener implements Listener {

    private final Plugin plugin;
    private final Houses houses;

    HouseListener(Plugin plugin, Houses houses) {
        this.plugin = plugin;
        this.houses = houses;
    }

    /** The house whose room this block is in, or null. */
    private HouseSpec room(Location at) {
        HouseSpec h = houses.at(at);
        return h != null && houses.inRoom(h, at) ? h : null;
    }

    private boolean blocked(Material type) {
        return houses.settings().blockedBlocks().contains(type.name());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (blocked(event.getBlockPlaced().getType()) && room(event.getBlock().getLocation()) != null) {
            event.setCancelled(true);
            no(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent event) {
        if (event.getBucket() == Material.LAVA_BUCKET && blocked(Material.LAVA) && room(event.getBlock().getLocation()) != null) {
            event.setCancelled(true);
            no(event.getPlayer());
        }
    }

    private static void no(Player player) {
        player.sendMessage(Component.text("That could break the house, so it isn't allowed in here.", NamedTextColor.RED));
    }

    /** From now on this spot holds the renter's own block. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlaced(BlockPlaceEvent event) {
        HouseSpec h = room(event.getBlock().getLocation());
        if (h != null) {
            houses.takeOriginal(h, event.getBlock().getLocation());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        HouseSpec h = room(event.getBlock().getLocation());
        if (h != null && houses.takeOriginal(h, event.getBlock().getLocation())) {
            event.setDropItems(false);
            event.setExpToDrop(0);
        }
    }

    /** A tree grown inside must not push leaves through the roof. */
    @EventHandler(ignoreCancelled = true)
    public void onGrow(StructureGrowEvent event) {
        HouseSpec h = room(event.getLocation());
        if (h != null && !event.getBlocks().stream().allMatch(b -> houses.inRoom(h, b.getLocation()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!event.hasChangedBlock() || !houses.anyBans() || houses.bannedAt(event.getPlayer(), event.getTo()) == null) {
            return;
        }
        if (houses.bannedAt(event.getPlayer(), event.getFrom()) != null) {
            houses.keepOut(event.getPlayer(), event.getTo());   // already inside: walk them out
        } else {
            event.setCancelled(true);
            event.getPlayer().sendActionBar(Component.text("You're banned from this house.", NamedTextColor.RED));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (houses.anyBans() && houses.bannedAt(event.getPlayer(), event.getTo()) != null) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(Component.text("You're banned from that house.", NamedTextColor.RED));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                houses.keepOut(player, player.getLocation());
                houses.remind(player);
            }
        }, 60L);
    }
}
