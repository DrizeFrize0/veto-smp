package io.github.drizefrize0.vetocore.houses;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.domains.DefaultDomain;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import org.bukkit.World;

/**
 * The WorldGuard regions of the houses, all above the "spawn" region (priority 0):
 * house-&lt;id&gt; = the room (renter = owner, trusted = members), house-&lt;id&gt;-door = the front door, which anyone may open.
 * Everything not set here (no PvP, no mobs, ...) still comes from "spawn". Only loaded when WorldGuard is installed.
 */
final class HouseRegions {

    private static final int PRIORITY = 10;

    private HouseRegions() {
    }

    /** Makes the regions match the rental (null = empty house, nobody can build). False if WorldGuard has no regions in this world. */
    static boolean sync(World world, HouseSpec house, HouseSpec.Pos hub, Rental rental) {
        RegionManager regions = WorldGuard.getInstance().getPlatform().getRegionContainer().get(BukkitAdapter.adapt(world));
        if (regions == null) {
            return false;
        }
        ProtectedRegion room = region(regions, "house-" + house.id(), house.min().plus(hub), house.max().plus(hub));
        DefaultDomain owners = new DefaultDomain();
        DefaultDomain members = new DefaultDomain();
        if (rental != null && !rental.leaving) {
            owners.addPlayer(rental.owner);
            rental.trusted.keySet().forEach(members::addPlayer);
        }
        room.setOwners(owners);
        room.setMembers(members);
        room.setFlag(Flags.ITEM_DROP, StateFlag.State.ALLOW);   // spawn denies it, but you have to sort your chests
        regions.addRegion(room);

        HouseSpec.Pos door = house.door().plus(hub);
        ProtectedRegion front = region(regions, "house-" + house.id() + "-door", door, door.plus(new HouseSpec.Pos(0, 1, 0)));
        front.setOwners(new DefaultDomain());
        front.setMembers(new DefaultDomain());
        front.setFlag(Flags.USE, StateFlag.State.ALLOW);
        regions.addRegion(front);
        return true;
    }

    /** A region with these corners that keeps the flags staff set on the old one. */
    private static ProtectedRegion region(RegionManager regions, String id, HouseSpec.Pos a, HouseSpec.Pos b) {
        ProtectedRegion region = new ProtectedCuboidRegion(id, BlockVector3.at(a.x(), a.y(), a.z()), BlockVector3.at(b.x(), b.y(), b.z()));
        ProtectedRegion old = regions.getRegion(id);
        if (old != null) {
            region.copyFrom(old);
        }
        region.setPriority(PRIORITY);
        return region;
    }
}
