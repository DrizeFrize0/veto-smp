package io.github.drizefrize0.vetocore.quests;

import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/** Plain Java quest maths: which quests a player gets today, and login streaks. Tested without a server. */
public final class QuestRules {

    private QuestRules() {
    }

    public static String dayKey(LocalDate day) {
        return "d:" + day;
    }

    public static String weekKey(LocalDate day) {
        return "w:" + day.get(IsoFields.WEEK_BASED_YEAR) + "-" + day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
    }

    /**
     * The same player gets the same quests all period, with nothing stored: the pick is seeded by
     * their UUID and the period. Different players get different quests.
     */
    public static List<QuestDef> pick(List<QuestDef> pool, int count, UUID player, String period) {
        List<QuestDef> copy = new ArrayList<>(pool);
        long seed = player.getMostSignificantBits() ^ player.getLeastSignificantBits() ^ ((long) period.hashCode() << 16);
        java.util.Collections.shuffle(copy, new Random(seed));
        return copy.subList(0, Math.min(count, copy.size()));
    }

    /** New streak after logging in today. Same day = unchanged, yesterday = +1, longer gap = back to 1. */
    public static int nextStreak(LocalDate last, int streak, LocalDate today) {
        if (last == null) {
            return 1;
        }
        if (last.equals(today)) {
            return streak;
        }
        return last.plusDays(1).equals(today) ? streak + 1 : 1;
    }

    /** Money for a streak day from a table like [50, 75, 100, ...]. Past the end, the last value repeats. */
    public static int streakReward(int streak, List<Integer> table) {
        if (table.isEmpty() || streak < 1) {
            return 0;
        }
        return table.get(Math.min(streak, table.size()) - 1);
    }

    public static String bar(int progress, int amount) {
        int filled = amount <= 0 ? 10 : (int) Math.min(10, (long) progress * 10 / amount);
        return "■".repeat(filled) + "□".repeat(10 - filled);
    }
}
