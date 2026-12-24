package io.github.drizefrize0.vetocore.houses;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * One rentable house from houses.yml (written by the spawn generator). Every position is a block offset from
 * hub.center. The room (min..max) is the only part a renter can change: walls, floor, roof and door stay ours.
 * No Minecraft code, so it's unit tested.
 */
public record HouseSpec(String id, String name, String feature, String tier, Pos min, Pos max, Pos door, Pos sign, Pos spawn, float yaw) {

    /** Bigger than any house should be. Stops a typo from handing out half the hub. */
    static final int MAX_SIDE = 32;

    public record Pos(int x, int y, int z) {
        public Pos plus(Pos o) {
            return new Pos(x + o.x, y + o.y, z + o.z);
        }
    }

    public int width() {
        return max.x - min.x + 1;
    }

    public int height() {
        return max.y - min.y + 1;
    }

    public int length() {
        return max.z - min.z + 1;
    }

    public int volume() {
        return width() * height() * length();
    }

    public boolean inRoom(int x, int y, int z) {
        return x >= min.x && x <= max.x && y >= min.y && y <= max.y && z >= min.z && z <= max.z;
    }

    /** The room or the doorway (two blocks high). */
    public boolean contains(int x, int y, int z) {
        return inRoom(x, y, z) || (x == door.x && z == door.z && (y == door.y || y == door.y + 1));
    }

    /** Number of a block inside the room, 0 to volume()-1. */
    public int index(int x, int y, int z) {
        return ((y - min.y) * length() + (z - min.z)) * width() + (x - min.x);
    }

    /** Which way the front looks: {x, z}, one of them 0 and the other -1 or 1. */
    public int[] outward() {
        if (door.x > max.x) {
            return new int[] {1, 0};
        }
        if (door.x < min.x) {
            return new int[] {-1, 0};
        }
        return door.z > max.z ? new int[] {0, 1} : new int[] {0, -1};
    }

    /** Where to put someone who has to leave: in front of the door. */
    public Pos outside() {
        int[] out = outward();
        return new Pos(door.x + out[0], door.y, door.z + out[1]);
    }

    /** Its own name ("The Enchanter's Loft"), or "West 1" for west-1 when it has none. */
    public String label() {
        if (!name.isEmpty()) {
            return name;
        }
        String t = id.replace('-', ' ');
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    /** The "homes" section. Bad houses are skipped and explained in problems, the rest still load. */
    public static List<HouseSpec> parse(Map<String, ?> homes, List<String> problems) {
        List<HouseSpec> out = new ArrayList<>();
        if (homes == null) {
            return out;
        }
        for (Map.Entry<String, ?> e : homes.entrySet()) {
            try {
                HouseSpec spec = one(e.getKey(), e.getValue());
                for (HouseSpec other : out) {
                    if (spec.overlaps(other)) {
                        throw new IllegalArgumentException("overlaps " + other.id());
                    }
                }
                out.add(spec);
            } catch (IllegalArgumentException ex) {
                problems.add(e.getKey() + ": " + ex.getMessage());
            }
        }
        return out;
    }

    private boolean overlaps(HouseSpec o) {
        return min.x <= o.max.x && max.x >= o.min.x && min.y <= o.max.y && max.y >= o.min.y && min.z <= o.max.z && max.z >= o.min.z;
    }

    private static HouseSpec one(String id, Object value) {
        if (!id.matches("[a-z][a-z0-9-]{0,23}")) {
            throw new IllegalArgumentException("ids are lowercase letters, digits and - only");
        }
        if (!(value instanceof Map<?, ?> m)) {
            throw new IllegalArgumentException("not a section");
        }
        Pos a = pos(m, "min");
        Pos b = pos(m, "max");
        Pos min = new Pos(Math.min(a.x, b.x), Math.min(a.y, b.y), Math.min(a.z, b.z));
        Pos max = new Pos(Math.max(a.x, b.x), Math.max(a.y, b.y), Math.max(a.z, b.z));
        Object tier = m.get("tier");
        Object yaw = m.get("yaw");
        HouseSpec s = new HouseSpec(id, text(m, "name"), text(m, "feature"), tier == null ? "low" : tier.toString(), min, max, pos(m, "door"), pos(m, "sign"), pos(m, "spawn"),
                yaw instanceof Number n ? n.floatValue() : 0f);
        if (s.width() > MAX_SIDE || s.height() > MAX_SIDE || s.length() > MAX_SIDE) {
            throw new IllegalArgumentException("the room is bigger than " + MAX_SIDE + " blocks");
        }
        if (s.inRoom(s.door.x, s.door.y, s.door.z)) {
            throw new IllegalArgumentException("the door must be outside the room");
        }
        if (!s.inRoom(s.spawn.x, s.spawn.y, s.spawn.z)) {
            throw new IllegalArgumentException("spawn must be inside the room");
        }
        return s;
    }

    /** Shown on the boards, which read MiniMessage tags: so no tags or placeholders in here. */
    private static String text(Map<?, ?> m, String key) {
        Object v = m.get(key);
        return v == null ? "" : v.toString().replaceAll("[<>%\\\\]", "").strip();
    }

    private static Pos pos(Map<?, ?> m, String key) {
        if (!(m.get(key) instanceof List<?> l) || l.size() != 3 || !l.stream().allMatch(v -> v instanceof Integer)) {
            throw new IllegalArgumentException(key + " needs [x, y, z] in whole blocks");
        }
        return new Pos((Integer) l.get(0), (Integer) l.get(1), (Integer) l.get(2));
    }
}
