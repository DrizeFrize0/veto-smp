package io.github.drizefrize0.vetocore.bounty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BountyTest {

    private final BountyRules.Settings s = new BountyRules.Settings(true, 100, 100000, 10);

    @Test
    void amountsAndFee() {
        assertEquals(500, BountyRules.parse("$500"));
        assertEquals(2000, BountyRules.parse("2k"));
        assertEquals(-1, BountyRules.parse("lots"));
        assertNotNull(BountyRules.checkAmount(50, s));
        assertNull(BountyRules.checkAmount(500, s));
        assertEquals(550, BountyRules.cost(500, s));
        assertEquals(112, BountyRules.cost(101, s)); // 10% of 101 = 10.1, rounds up to 11
    }

    @Test
    void claimPaysTheTotalOnce() throws Exception {
        try (BountyStore store = new BountyStore(Files.createTempDirectory("b").resolve("bounties.db"))) {
            UUID target = UUID.randomUUID();
            store.add(target, "Steve", UUID.randomUUID(), 300, Instant.now());
            store.add(target, "Steve", UUID.randomUUID(), 200, Instant.now());
            assertEquals(500, store.total(target));
            assertEquals("Steve", store.top(10).get(0).name());
            assertEquals(500, store.claim(target));
            assertEquals(0, store.claim(target));
        }
    }
}
