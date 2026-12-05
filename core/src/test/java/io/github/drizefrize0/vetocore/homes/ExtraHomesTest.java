package io.github.drizefrize0.vetocore.homes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExtraHomesTest {

    private final HomeRules.Settings s = new HomeRules.Settings(true, 5000, 5,
            Map.of("default", 3, "explorer", 5, "veteran", 6, "legend", 8));

    @Test
    void priceDoublesAndStopsAtTheCap() {
        assertEquals(5000, HomeRules.price(0, s));
        assertEquals(10000, HomeRules.price(1, s));
        assertEquals(80000, HomeRules.price(4, s));
        assertEquals(-1, HomeRules.price(5, s));
        assertEquals(-1, HomeRules.price(-1, s));
    }

    @Test
    void tierStacksOnTheBestRank() {
        assertEquals(3, HomeRules.rankHomes(s, name -> false));
        assertEquals(6, HomeRules.rankHomes(s, Set.of("explorer", "veteran")::contains));
        assertEquals(0, HomeRules.tier(6, 0));
        assertEquals(8, HomeRules.tier(6, 2));
        assertEquals(HomeRules.MAX_TIER, HomeRules.tier(18, 5));
    }

    @Test
    void aDoubleClickBuysOnlyOne() throws Exception {
        try (HomeStore store = new HomeStore(Files.createTempDirectory("h").resolve("homes.db"))) {
            UUID p = UUID.randomUUID();
            assertNull(store.get(p));
            assertTrue(store.buy(p, 0));
            assertFalse(store.buy(p, 0)); // second click with the old count
            assertEquals(1, store.get(p).bought());
            store.setApplied(p, 4);
            assertEquals(4, store.get(p).applied());
        }
    }
}
