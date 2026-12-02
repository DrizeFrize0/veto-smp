package io.github.drizefrize0.vetocore.founder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FounderTest {

    @TempDir
    Path dir;

    private final Instant until = Instant.parse("2027-01-16T20:59:59Z");

    @Test
    void windowIsOpenOnlyBeforeTheDeadline() {
        FounderWindow window = new FounderWindow(true, until);
        assertTrue(window.isOpen(Instant.parse("2027-01-02T15:00:00Z")));
        assertFalse(window.isOpen(until));
        assertFalse(window.isOpen(Instant.parse("2027-02-01T00:00:00Z")));
        assertFalse(new FounderWindow(false, until).isOpen(Instant.parse("2027-01-02T15:00:00Z")));
        assertFalse(new FounderWindow(true, null).isOpen(Instant.EPOCH));
    }

    @Test
    void fillsCommandAndRejectsWeirdNames() {
        assertEquals("lp user Steve_1 parent add founder",
                FounderWindow.command("lp user %player% parent add founder", "Steve_1", "u"));
        assertThrows(IllegalArgumentException.class,
                () -> FounderWindow.command("lp user %player% parent add founder", "x; op me", "u"));
    }

    @Test
    void storeAddsEachPlayerOnceAndRemembers() throws Exception {
        UUID steve = UUID.randomUUID();
        try (FounderStore store = new FounderStore(dir.resolve("founders.db"))) {
            assertFalse(store.isFounder(steve));
            assertTrue(store.add(steve, "Steve", Instant.EPOCH));
            assertFalse(store.add(steve, "Steve", Instant.EPOCH), "second add is a no-op");
            assertEquals(1, store.count());
        }
        try (FounderStore reopened = new FounderStore(dir.resolve("founders.db"))) {
            assertTrue(reopened.isFounder(steve));
        }
    }
}
