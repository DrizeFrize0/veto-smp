package io.github.drizefrize0.vetocore.quests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QuestRulesTest {

    private static List<QuestDef> pool(int n) {
        List<QuestDef> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(new QuestDef("q" + i, QuestDef.Type.MINE, Set.of(), 1, "Q" + i, List.of()));
        }
        return out;
    }

    @Test
    void sameQuestsAllDayDifferentTomorrow() {
        UUID p = UUID.randomUUID();
        List<QuestDef> pool = pool(13);
        String today = QuestRules.dayKey(LocalDate.of(2027, 1, 2));
        assertEquals(QuestRules.pick(pool, 3, p, today), QuestRules.pick(pool, 3, p, today));
        assertEquals(3, QuestRules.pick(pool, 3, p, today).size());
        int same = 0;
        for (int d = 3; d < 13; d++) {
            if (QuestRules.pick(pool, 3, p, QuestRules.dayKey(LocalDate.of(2027, 1, d))).equals(QuestRules.pick(pool, 3, p, today))) {
                same++;
            }
        }
        assertTrue(same < 3);
        assertEquals(2, QuestRules.pick(pool(2), 3, p, today).size());
    }

    @Test
    void weekKeysChangeOnMonday() {
        assertEquals(QuestRules.weekKey(LocalDate.of(2027, 1, 4)), QuestRules.weekKey(LocalDate.of(2027, 1, 10)));
        assertNotEquals(QuestRules.weekKey(LocalDate.of(2027, 1, 10)), QuestRules.weekKey(LocalDate.of(2027, 1, 11)));
    }

    @Test
    void streaks() {
        LocalDate d = LocalDate.of(2027, 1, 5);
        assertEquals(1, QuestRules.nextStreak(null, 0, d));
        assertEquals(4, QuestRules.nextStreak(d.minusDays(1), 3, d));
        assertEquals(3, QuestRules.nextStreak(d, 3, d));
        assertEquals(1, QuestRules.nextStreak(d.minusDays(2), 3, d));
        List<Integer> table = List.of(50, 75, 100);
        assertEquals(50, QuestRules.streakReward(1, table));
        assertEquals(100, QuestRules.streakReward(30, table));
    }

    @Test
    void matching() {
        QuestDef coal = new QuestDef("c", QuestDef.Type.MINE, Set.of("COAL_ORE"), 5, "Coal", List.of());
        assertTrue(coal.matches(QuestDef.Type.MINE, "coal_ore"));
        assertFalse(coal.matches(QuestDef.Type.MINE, "STONE"));
        assertFalse(coal.matches(QuestDef.Type.KILL, "COAL_ORE"));
        assertTrue(new QuestDef("k", QuestDef.Type.KILL, Set.of(), 5, "Any", List.of()).matches(QuestDef.Type.KILL, "ZOMBIE"));
    }

    @Test
    void storePaysOnceAndKeepsStreak() throws Exception {
        try (QuestStore store = new QuestStore(Files.createTempDirectory("q").resolve("quests.db"))) {
            UUID p = UUID.randomUUID();
            store.save(p, "d:x", "coal", 3);
            assertEquals(Map.of("coal", 3), store.load(p, "d:x"));
            assertTrue(store.complete(p, "d:x", "coal", 5));
            assertFalse(store.complete(p, "d:x", "coal", 5));
            store.save(p, "d:x", "coal", 1); // late save after completion doesn't undo it
            assertEquals(Map.of("coal", -1), store.load(p, "d:x"));
            LocalDate d = LocalDate.of(2027, 1, 5);
            assertTrue(store.recordLogin(p, d, 1));
            assertFalse(store.recordLogin(p, d, 1));
            assertEquals(new QuestStore.Streak(d, 1), store.streak(p));
        }
    }
}
