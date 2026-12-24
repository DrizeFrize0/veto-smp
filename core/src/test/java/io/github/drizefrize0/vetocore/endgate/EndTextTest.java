package io.github.drizefrize0.vetocore.endgate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class EndTextTest {

    private static final Instant NOW = Instant.parse("2027-02-01T16:00:00Z");

    @Test
    void sealedOpenAndCountingDown() {
        assertEquals("Sealed until the live opening", EndText.status(false, "", NOW));
        assertEquals("Sealed until the live opening", EndText.status(false, "next week", NOW));
        assertEquals("Opens in 5d 0h", EndText.status(false, "2027-02-06T19:00:00+03:00", NOW));
        assertEquals("Opens in 1h 30m", EndText.status(false, "2027-02-01T20:30:00+03:00", NOW));
        assertEquals("Opening any moment now", EndText.status(false, "2027-02-01T18:00:00+03:00", NOW));
        assertEquals("Open: find a stronghold", EndText.status(true, "2027-02-06T19:00:00+03:00", NOW));
    }
}
