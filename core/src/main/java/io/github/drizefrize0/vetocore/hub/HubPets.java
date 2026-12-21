package io.github.drizefrize0.vetocore.hub;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Breedable;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fox;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.PolarBear;
import org.bukkit.entity.Rabbit;
import org.bukkit.entity.Snowman;
import org.bukkit.entity.Wolf;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Christmas animals that wander round the hub (snow golems, snow foxes, snowy wolves, white rabbits and cat, a
 * polar bear cub), plus a guard that keeps hostile mobs out of the square. The animals can't be hurt, tamed,
 * leashed, fed or named; they never leave the plaza (walked back, or teleported if lost); and they are not saved
 * with the world, so they are respawned instead of piling up. Config: hub.pets (list, see PetRules.DEFAULT),
 * hub.pets-enabled, hub.keep-mobs-out.
 */
public final class HubPets implements Listener {

    private final JavaPlugin plugin;
    private final Supplier<Location> center;
    private final NamespacedKey key;
    private final List<PetRules.Pet> roster;
    private final UUID[] alive;

    public HubPets(JavaPlugin plugin, Supplier<Location> center) {
        this.plugin = plugin;
        this.center = center;
        this.key = new NamespacedKey(plugin, "hubpet");
        List<String> problems = new ArrayList<>();
        List<String> lines = plugin.getConfig().isList("hub.pets") ? plugin.getConfig().getStringList("hub.pets")
                : PetRules.DEFAULT;
        this.roster = plugin.getConfig().getBoolean("hub.pets-enabled", true) ? PetRules.parse(lines, problems) : List.of();
        problems.forEach(p -> plugin.getLogger().warning("hub.pets: " + p));
        this.alive = new UUID[roster.size()];
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 100L, 40L);
    }

    private boolean isPet(Entity e) {
        return e.getPersistentDataContainer().has(key, PersistentDataType.INTEGER);
    }

    /** hub.plaza-offset: where the middle of the plaza is, north (-) of the spawn point. */
    private int plazaDz() {
        return plugin.getConfig().getInt("hub.plaza-offset", PetRules.TREE_DZ);
    }

    /** Every 2 seconds: respawn missing pets while someone is near, keep them in, clear hostile mobs out. */
    private void tick() {
        Location c = center.get();
        if (c == null) {
            return;
        }
        World w = c.getWorld();
        Location tree = c.clone().add(0, 0, plazaDz());
        if (!tree.isChunkLoaded() || w.getNearbyPlayers(tree, PetRules.HALF + 16).isEmpty()) {
            return;
        }
        if (plugin.getConfig().getBoolean("hub.keep-mobs-out", true)) {
            for (Entity e : w.getNearbyEntities(tree, PetRules.HALF, 64, PetRules.HALF)) {
                if (e instanceof Enemy && !isPet(e) && e.customName() == null) {
                    e.remove();                       // no drops, no death animation: just gone
                }
            }
        }
        for (int i = 0; i < roster.size(); i++) {
            Entity e = alive[i] == null ? null : plugin.getServer().getEntity(alive[i]);
            if (e == null || !e.isValid()) {
                alive[i] = spawn(i, c);
                continue;
            }
            double d = Math.hypot(e.getLocation().getX() - tree.getX(), e.getLocation().getZ() - tree.getZ());
            switch (PetRules.leash(d)) {
                case TELEPORT -> {
                    Location home = spot(i, c);
                    if (home != null) {
                        e.teleport(home);
                    }
                }
                case WALK_BACK -> {
                    if (e instanceof Mob m) {
                        Location home = spot(i, c);
                        if (home != null) {
                            m.getPathfinder().moveTo(home, 1.0);
                        }
                    }
                }
                default -> {
                }
            }
        }
    }

    /** Pet i's home, moved to the nearest spot with ground under it and room to stand. Null if none nearby. */
    private Location spot(int i, Location c) {
        double[] h = PetRules.home(i, roster.size(), plazaDz());
        World w = c.getWorld();
        int bx = (int) Math.floor(c.getX() + h[0]);
        int bz = (int) Math.floor(c.getZ() + h[1]);
        for (int r = 0; r <= 6; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    for (int dy = -2; dy <= 3; dy++) {
                        Block feet = w.getBlockAt(bx + dx, c.getBlockY() + dy, bz + dz);
                        if (feet.isPassable() && !feet.isLiquid() && feet.getRelative(0, 1, 0).isPassable()
                                && feet.getRelative(0, -1, 0).getType().isSolid()) {
                            return feet.getLocation().add(0.5, 0, 0.5);
                        }
                    }
                }
            }
        }
        return null;
    }

    private UUID spawn(int i, Location c) {
        Location at = spot(i, c);
        if (at == null || !at.isChunkLoaded()) {
            return null;
        }
        PetRules.Pet pet = roster.get(i);
        Class<? extends LivingEntity> type = switch (pet.kind()) {
            case "snow_golem" -> Snowman.class;
            case "fox" -> Fox.class;
            case "wolf" -> Wolf.class;
            case "rabbit" -> Rabbit.class;
            case "polar_bear" -> PolarBear.class;
            default -> Cat.class;
        };
        LivingEntity e = at.getWorld().spawn(at, type, mob -> {
            mob.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, i);
            mob.setPersistent(false);                 // never saved: respawned by tick(), so no duplicates pile up
            mob.setRemoveWhenFarAway(false);
            mob.setInvulnerable(true);
            mob.setCanPickupItems(false);
            mob.setCollidable(false);                 // walk through players instead of pushing them about
            switch (mob) {
                case Fox f -> f.setFoxType(Fox.Type.SNOW);
                case Wolf wolf -> wolf.setVariant(Wolf.Variant.SNOWY);
                case Rabbit r -> r.setRabbitType(Rabbit.Type.WHITE);
                case Cat cat -> cat.setCatType(Cat.Type.WHITE);
                default -> {
                }
            }
            if (mob instanceof Ageable a && pet.look().equals("baby")) {
                a.setBaby();
            }
            if (mob instanceof Breedable b) {
                b.setAgeLock(true);                   // the cub stays a cub
            }
        });
        return e.getUniqueId();
    }

    /** WorldGuard's mob-spawning deny would block our own animals too: let tagged ones through. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSpawn(CreatureSpawnEvent event) {
        if (isPet(event.getEntity())) {
            event.setCancelled(false);
            return;
        }
        Location c = center.get();
        if (c == null || !(event.getEntity() instanceof Enemy)
                || !plugin.getConfig().getBoolean("hub.keep-mobs-out", true)) {
            return;
        }
        Location l = event.getLocation();
        if (l.getWorld().equals(c.getWorld()) && PetRules.inHub(l.getX() - c.getX(), l.getZ() - c.getZ(), plazaDz())) {
            event.setCancelled(true);
        }
    }

    /** No taming, leashing, feeding, naming, dyeing or riding. */
    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (isPet(event.getRightClicked())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (isPet(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    /** Pets never go after players (a wolf or bear cub getting cross); snow golems may still pelt monsters. */
    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (isPet(event.getEntity()) && !(event.getTarget() instanceof Enemy)) {
            event.setCancelled(true);
        }
    }

    /** Snow golems leave a snow trail; not on the plaza. */
    @EventHandler(ignoreCancelled = true)
    public void onTrail(EntityBlockFormEvent event) {
        if (isPet(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    /** Called on disable: take the animals away so a reload doesn't double them. */
    public void removeAll() {
        for (UUID id : alive) {
            Entity e = id == null ? null : plugin.getServer().getEntity(id);
            if (e != null) {
                e.remove();
            }
        }
    }
}
