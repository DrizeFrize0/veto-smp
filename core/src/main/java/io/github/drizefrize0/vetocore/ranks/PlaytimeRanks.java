package io.github.drizefrize0.vetocore.ranks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Playtime ranks (Settler, Explorer, Veteran, Legend). Plain Java so it's tested without a server.
 * A rank is given once, the first time a player's playtime reaches its hours.
 */
public final class PlaytimeRanks {

    public record Rank(String id, String name, int hours, List<String> commands) {
    }

    private final List<Rank> ranks;

    public PlaytimeRanks(List<Rank> ranks) {
        List<Rank> sorted = new ArrayList<>(ranks);
        sorted.sort(Comparator.comparingInt(Rank::hours));
        this.ranks = List.copyOf(sorted);
    }

    public List<Rank> all() {
        return ranks;
    }

    /** Ranks the player has reached but not been given yet, lowest first. */
    public List<Rank> due(long playMinutes, Set<String> given) {
        List<Rank> out = new ArrayList<>();
        for (Rank r : ranks) {
            if (playMinutes >= r.hours() * 60L && !given.contains(r.id())) {
                out.add(r);
            }
        }
        return out;
    }

    /** The highest rank reached by playtime, or null for none. */
    public Rank current(long playMinutes) {
        Rank best = null;
        for (Rank r : ranks) {
            if (playMinutes >= r.hours() * 60L) {
                best = r;
            }
        }
        return best;
    }

    /** The next rank to reach, or null if the player has them all. */
    public Rank next(long playMinutes) {
        for (Rank r : ranks) {
            if (playMinutes < r.hours() * 60L) {
                return r;
            }
        }
        return null;
    }

    /** A 10-slot text bar like "■■■■□□□□□□" for progress from the current rank to the next. */
    public static String bar(long playMinutes, int fromHours, int toHours) {
        long span = Math.max(1, (toHours - fromHours) * 60L);
        long done = Math.max(0, Math.min(span, playMinutes - fromHours * 60L));
        int filled = (int) (done * 10 / span);
        return "■".repeat(filled) + "□".repeat(10 - filled);
    }

    public static String hoursText(long minutes) {
        long h = minutes / 60;
        long m = minutes % 60;
        return h == 0 ? m + "m" : h + "h " + m + "m";
    }
}
