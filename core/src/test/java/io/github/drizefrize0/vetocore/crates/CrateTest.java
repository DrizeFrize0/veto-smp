package io.github.drizefrize0.vetocore.crates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CrateTest {

    @Test
    void oddsFollowWeights() {
        List<CrateRoll.Reward> rewards = List.of(new CrateRoll.Reward("common", 90, List.of()), new CrateRoll.Reward("rare", 10, List.of()));
        Random random = new Random(42);
        Map<String, Integer> count = new HashMap<>();
        for (int i = 0; i < 10000; i++) {
            count.merge(CrateRoll.pick(rewards, random).name(), 1, Integer::sum);
        }
        assertTrue(count.get("rare") > 800 && count.get("rare") < 1200, count.toString());
        assertNull(CrateRoll.pick(List.of(), random));
        assertEquals("10.0%", new CrateRoll.Crate("c", "C", "CHEST", rewards).chance(rewards.get(1)));
    }

    @Test
    void keysAreCountedAndCantGoNegative() throws Exception {
        try (CrateStore store = new CrateStore(Files.createTempDirectory("c").resolve("crates.db"))) {
            UUID p = UUID.randomUUID();
            assertFalse(store.take(p, "vote"));
            store.give(p, "vote", 2);
            assertTrue(store.take(p, "vote"));
            assertTrue(store.take(p, "vote"));
            assertFalse(store.take(p, "vote"));
            assertEquals(Map.of("vote", 0), store.keys(p));
        }
    }
}
