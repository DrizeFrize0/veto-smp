package io.github.drizefrize0.vetocore.stats;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Map;

/**
 * One player's numbers, read from Minecraft's own stats file (world/stats/&lt;uuid&gt;.json).
 * Pure parsing, no Bukkit, so it's unit tested.
 */
public record PlayerStats(long playtimeMinutes, long deaths, long mobKills, long playerKills, long blocksMined,
        long walkedKm) {

    public static final PlayerStats EMPTY = new PlayerStats(0, 0, 0, 0, 0, 0);

    /** The stats /top can sort by. The key is what the bot sends. */
    public enum Stat {
        PLAYTIME("playtime"), DEATHS("deaths"), KILLS("kills"), PVP("pvp"), MINED("mined"), WALKED("walked");

        public final String key;

        Stat(String key) {
            this.key = key;
        }

        public static Stat fromKey(String key) {
            for (Stat stat : values()) {
                if (stat.key.equals(key)) {
                    return stat;
                }
            }
            return null;
        }
    }

    public long get(Stat stat) {
        return switch (stat) {
            case PLAYTIME -> playtimeMinutes;
            case DEATHS -> deaths;
            case KILLS -> mobKills;
            case PVP -> playerKills;
            case MINED -> blocksMined;
            case WALKED -> walkedKm;
        };
    }

    public Map<String, Object> toJson() {
        return Map.of("playtime", playtimeMinutes, "deaths", deaths, "kills", mobKills, "pvp", playerKills,
                "mined", blocksMined, "walked", walkedKm);
    }

    /** Parses a stats file. Anything missing or broken counts as 0, never an error. */
    public static PlayerStats parse(String json) {
        JsonObject stats;
        try {
            JsonElement root = JsonParser.parseString(json);
            stats = root.isJsonObject() ? object(root.getAsJsonObject(), "stats") : null;
        } catch (RuntimeException e) {
            return EMPTY;
        }
        if (stats == null) {
            return EMPTY;
        }
        JsonObject custom = object(stats, "minecraft:custom");
        long ticks = number(custom, "minecraft:play_time");
        long cm = number(custom, "minecraft:walk_one_cm") + number(custom, "minecraft:sprint_one_cm");
        return new PlayerStats(
                ticks / 1200, // 20 ticks a second, 60 seconds a minute
                number(custom, "minecraft:deaths"),
                number(custom, "minecraft:mob_kills"),
                number(custom, "minecraft:player_kills"),
                sum(object(stats, "minecraft:mined")),
                cm / 100_000);
    }

    private static JsonObject object(JsonObject parent, String key) {
        if (parent == null) {
            return null;
        }
        JsonElement value = parent.get(key);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : null;
    }

    private static long number(JsonObject parent, String key) {
        if (parent == null) {
            return 0;
        }
        JsonElement value = parent.get(key);
        try {
            return value != null && value.isJsonPrimitive() ? Math.max(0, value.getAsLong()) : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static long sum(JsonObject counts) {
        if (counts == null) {
            return 0;
        }
        long total = 0;
        for (String key : counts.keySet()) {
            total += number(counts, key);
        }
        return total;
    }
}
