package io.github.drizefrize0.vetocore.events;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class EventTextTest {

    private static final ZoneId AMMAN = ZoneId.of("Asia/Amman");
    // Sat 2 Jan 2027, 7 PM Amman = 16:00 UTC
    private static final Instant START = Instant.parse("2027-01-02T16:00:00Z");

    @Test
    void farAwayShowsDayAndTime() {
        assertEquals("Sat 7 PM", EventText.when(START, Instant.parse("2026-12-30T10:00:00Z"), AMMAN));
        assertEquals("Sat 7:30 PM", EventText.when(START.plusSeconds(1800), Instant.parse("2026-12-30T10:00:00Z"), AMMAN));
    }

    @Test
    void underADayCountsDown() {
        assertEquals("in 2h 10m", EventText.when(START, START.minusSeconds(2 * 3600 + 600), AMMAN));
        assertEquals("in 3h", EventText.when(START, START.minusSeconds(3 * 3600), AMMAN));
        assertEquals("in 1m", EventText.when(START, START.minusSeconds(20), AMMAN));
        assertEquals("LIVE", EventText.when(START, START.plusSeconds(60), AMMAN));
    }
}
