package io.github.drizefrize0.vetocore.link;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LinkCodesTest {

    /** A clock the test can move forward. */
    private static final class TestClock extends Clock {
        Instant now = Instant.parse("2027-01-02T12:00:00Z");

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private final TestClock clock = new TestClock();
    private final LinkCodes codes = new LinkCodes(clock, Duration.ofMinutes(5));
    private final UUID steve = UUID.randomUUID();

    @Test
    void codeIsSixDigitsAndWorksOnce() {
        String code = codes.create(steve, "Steve");
        assertTrue(code.matches("\\d{6}"), code);

        LinkCodes.Pending pending = codes.consume(code).orElseThrow();
        assertEquals(steve, pending.uuid());
        assertEquals("Steve", pending.name());
        assertTrue(codes.consume(code).isEmpty(), "a code must not work twice");
    }

    @Test
    void expiredCodeIsRejected() {
        String code = codes.create(steve, "Steve");
        clock.now = clock.now.plus(Duration.ofMinutes(5));
        assertTrue(codes.consume(code).isEmpty());
    }

    @Test
    void codeStillWorksJustBeforeExpiry() {
        String code = codes.create(steve, "Steve");
        clock.now = clock.now.plus(Duration.ofMinutes(5)).minusSeconds(1);
        assertTrue(codes.consume(code).isPresent());
    }

    @Test
    void newCodeReplacesOldCodeForSamePlayer() {
        String first = codes.create(steve, "Steve");
        String second = codes.create(steve, "Steve");
        assertTrue(first.equals(second) || codes.consume(first).isEmpty());
        assertTrue(codes.consume(second).isPresent());
    }

    @Test
    void expiredCodesAreCleanedUp() {
        codes.create(UUID.randomUUID(), "A");
        codes.create(UUID.randomUUID(), "B");
        clock.now = clock.now.plus(Duration.ofMinutes(6));
        codes.create(steve, "Steve");
        assertEquals(1, codes.size());
    }

    @Test
    void unknownOrNullCodeIsRejected() {
        assertTrue(codes.consume("123456").isEmpty());
        assertTrue(codes.consume(null).isEmpty());
    }
}
