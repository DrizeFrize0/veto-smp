package io.github.drizefrize0.vetocore.warn;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WarnTest {

    @TempDir
    Path dir;

    private final Instant t0 = Instant.parse("2027-01-10T12:00:00Z");

    @Test
    void escalatesOnlyAtExactCounts() {
        Map<Integer, String> steps = Map.of(3, "essentials:tempban %player% 1d Reached %count% warnings",
                5, "/essentials:tempban %player% 7d x");
        assertEquals(Optional.empty(), Escalation.commandFor(steps, 2, "Steve"));
        assertEquals(Optional.of("essentials:tempban Steve 1d Reached 3 warnings"), Escalation.commandFor(steps, 3, "Steve"));
        assertEquals(Optional.empty(), Escalation.commandFor(steps, 4, "Steve"));
        assertEquals(Optional.of("essentials:tempban Steve 7d x"), Escalation.commandFor(steps, 5, "Steve"));
        assertThrows(IllegalArgumentException.class, () -> Escalation.commandFor(steps, 3, "x; op me"));
    }

    @Test
    void storesCountsWindowAndUnseen() throws Exception {
        UUID steve = UUID.randomUUID();
        try (WarnStore store = new WarnStore(dir.resolve("warns.db"))) {
            long old = store.add(steve, "Steve", "spam", "Mod", t0.minusSeconds(86_400 * 40L), true);
            long a = store.add(steve, "Steve", "caps", "Mod", t0, true);
            long b = store.add(steve, "Steve", "griefing", "Console", t0.plusSeconds(60), false);
            assertTrue(old < a && a < b);
            Instant from = t0.minusSeconds(86_400 * 30L);
            assertEquals(2, store.since(steve, from).size(), "the 40-day-old one doesn't count");
            assertEquals("griefing", store.since(steve, from).get(0).reason(), "newest first");
            assertEquals(1, store.unseen(steve).size());
            store.markSeen(steve);
            assertTrue(store.unseen(steve).isEmpty());
            assertTrue(store.remove(a));
            assertFalse(store.remove(a));
            assertEquals(1, store.since(steve, from).size());
        }
    }
}
