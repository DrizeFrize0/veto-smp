package io.github.drizefrize0.vetocore.anticheat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AlertThrottleTest {

    private final Instant t0 = Instant.parse("2027-01-05T18:00:00Z");

    @Test
    void sendsFirstThenFoldsRepeatsIntoTheNextOne() {
        AlertThrottle throttle = new AlertThrottle(Duration.ofSeconds(60));
        assertEquals(0, throttle.offer("Cheater", "Speed A", t0).orElseThrow().folded());
        assertTrue(throttle.offer("cheater", "speed a", t0.plusSeconds(5)).isEmpty(), "case doesn't matter");
        assertTrue(throttle.offer("Cheater", "Speed A", t0.plusSeconds(30)).isEmpty());
        assertEquals(2, throttle.offer("Cheater", "Speed A", t0.plusSeconds(61)).orElseThrow().folded());
    }

    @Test
    void differentChecksAndPlayersAreSeparate() {
        AlertThrottle throttle = new AlertThrottle(Duration.ofSeconds(60));
        assertTrue(throttle.offer("A", "Speed A", t0).isPresent());
        assertTrue(throttle.offer("A", "Reach A", t0).isPresent());
        assertTrue(throttle.offer("B", "Speed A", t0).isPresent());
    }
}
