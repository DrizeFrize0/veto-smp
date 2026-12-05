package io.github.drizefrize0.vetocore.vote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.drizefrize0.vetocore.events.EventSchedule;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

class VoteTimerTest {

    private static final ZoneId AMMAN = ZoneId.of("Asia/Amman");
    private final EventSchedule events = new EventSchedule(DayOfWeek.SATURDAY, LocalTime.of(19, 0), AMMAN,
            LocalDate.of(2027, 1, 2), List.of(new EventSchedule.Event("Treasure hunt", "")));
    private final Duration after = Duration.ofMinutes(90);

    private static Instant amman(String local) {
        return java.time.LocalDateTime.parse(local).atZone(AMMAN).toInstant();
    }

    @Test
    void closesRightAfterTheSaturdayEvent() {
        Instant opened = amman("2027-01-03T12:00"); // Sunday
        assertEquals(amman("2027-01-09T20:30"), VoteTimer.closeAt(events, opened, after));
        assertFalse(VoteTimer.closeDue(events, opened, after, amman("2027-01-09T20:29")));
        assertTrue(VoteTimer.closeDue(events, opened, after, amman("2027-01-09T20:30")));
        // Opened during the event: still closes after this one, not next week's.
        assertEquals(amman("2027-01-09T20:30"), VoteTimer.closeAt(events, amman("2027-01-09T19:30"), after));
        // Opened just after the result: runs to next Saturday.
        assertEquals(amman("2027-01-16T20:30"), VoteTimer.closeAt(events, amman("2027-01-09T20:31"), after));
    }

    @Test
    void opensOncePerWeek() {
        Instant now = amman("2027-01-03T12:05");
        Instant last = VoteTimer.lastOpen(now, AMMAN, DayOfWeek.SUNDAY, LocalTime.NOON);
        assertEquals(amman("2027-01-03T12:00"), last);
        assertEquals(amman("2026-12-27T12:00"), VoteTimer.lastOpen(amman("2027-01-03T11:59"), AMMAN, DayOfWeek.SUNDAY, LocalTime.NOON));
        assertTrue(VoteTimer.openDue(now, last, null));
        assertTrue(VoteTimer.openDue(now, last, amman("2026-12-27T12:00")));
        assertFalse(VoteTimer.openDue(now, last, amman("2027-01-03T12:01")));
        assertFalse(VoteTimer.openDue(amman("2027-01-05T12:00"), last, null)); // window passed
    }

    @Test
    void picksDifferentOptionsTheSameWayEachTime() {
        List<String> pool = List.of("A", "B", "C", "D", "E", "A");
        List<String> picked = VoteTimer.pick(pool, 3, 42);
        assertEquals(3, picked.size());
        assertEquals(3, picked.stream().distinct().count());
        assertEquals(picked, VoteTimer.pick(pool, 3, 42));
        assertEquals(List.of(), VoteTimer.pick(List.of("only"), 3, 1));
        assertEquals(2, VoteTimer.pick(List.of("x", "y"), 3, 1).size());
    }
}
