package io.github.drizefrize0.vetocore.hub;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The hub's Christmas animals (jado, 10 Dec: "i want them to walk around the spawn ... snow golem, white fox ...
 * and don't let mobs enter"). Real mobs that wander, no name lines. No Minecraft code, so it's unit tested.
 */
public final class PetRules {

    /** One animal: its kind and the look it gets. */
    public record Pet(String kind, String look) {
    }

    /** Default roster: small on purpose, the Pi has little spare CPU. */
    public static final List<String> DEFAULT = List.of(
            "snow_golem", "snow_golem", "snow_golem",
            "fox:snow", "fox:snow", "fox:snow",
            "wolf:snowy", "wolf:snowy",
            "rabbit:white", "rabbit:white",
            "polar_bear:baby",
            "cat:white");

    private static final List<String> KINDS = List.of("snow_golem", "fox", "wolf", "rabbit", "polar_bear", "cat");

    /** Max animals however long the config list is. */
    public static final int MAX = 24;

    /** Pets stay inside this many blocks of the tree (the plaza and the paths around it). */
    public static final double WANDER = 42;

    /** Further than this and they are teleported home instead of walked back. */
    public static final double LOST = 80;

    /**
     * The plaza's middle (the tree) is this far north of the spawn point in Mayor's Square (build_xmas_hub.py SPAWN).
     * Other hubs set their own in config: hub.plaza-offset.
     */
    public static final int TREE_DZ = -30;

    /** Half the hub's width (build_xmas_hub.py R): hostile mobs inside this box are removed. */
    public static final int HALF = 97;

    private PetRules() {
    }

    /** "fox:snow" lines from config; unknown kinds are skipped and explained in problems. */
    public static List<Pet> parse(List<String> lines, List<String> problems) {
        List<Pet> out = new ArrayList<>();
        for (String raw : lines) {
            if (out.size() >= MAX) {
                problems.add("more than " + MAX + " pets: the rest are ignored");
                break;
            }
            String line = raw.trim().toLowerCase(Locale.ROOT);
            String[] p = line.split(":", 2);
            if (!KINDS.contains(p[0])) {
                problems.add(raw + ": kind must be one of " + KINDS);
                continue;
            }
            out.add(new Pet(p[0], p.length > 1 ? p[1].trim() : ""));
        }
        return out;
    }

    /** What to do with a pet this far from the tree: stay, walk home, or teleport home. */
    public enum Leash { FREE, WALK_BACK, TELEPORT }

    public static Leash leash(double distance) {
        if (distance > LOST) {
            return Leash.TELEPORT;
        }
        return distance > WANDER ? Leash.WALK_BACK : Leash.FREE;
    }

    /** Inside the hub square (x, z relative to the spawn point)? Hostile mobs there are removed. */
    public static boolean inHub(double dx, double dz, int plazaDz) {
        return Math.abs(dx) <= HALF && Math.abs(dz - plazaDz) <= HALF;
    }

    /**
     * A home spot for pet number i of n: spread evenly round the tree in a ring between 16 and 36 blocks,
     * so they don't start on top of each other or inside the tree. Offsets from the spawn point.
     */
    public static double[] home(int i, int n, int plazaDz) {
        double a = (i * 2 * Math.PI) / Math.max(1, n) + 0.3;
        double r = 16 + (i % 3) * 10;
        return new double[] {Math.cos(a) * r, plazaDz + Math.sin(a) * r};
    }
}
