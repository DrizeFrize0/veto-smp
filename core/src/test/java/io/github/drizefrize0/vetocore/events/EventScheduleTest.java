package io.github.drizefrize0.vetocore.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

class EventScheduleTest {

    private final List<EventSchedule.Event> rotation = List.of(
            new EventSchedule.Event("Treasure hunt", "a"),
            new EventSchedule.Event("Build battle", "b"),
            new EventSchedule.Event("PvP tournament", "c"));
    private final EventSchedule schedule = new EventSchedule(DayOfWeek.SATURDAY, LocalTime.of(19, 0),
            ZoneId.of("Asia/Amman"), LocalDate.of(2027, 1, 2), rotation);

    // Amman is UTC+3 all year, so 19:00 there = 16:00 UTC.
    private final Instant launchEvent = Instant.parse("2027-01-02T16:00:00Z");

    @Test
    void firstEventIsLaunchDayBeforeLaunch() {
        EventSchedule.Occurrence next = schedule.next(Instant.parse("2026-12-20T10:00:00Z"));
        assertEquals(launchEvent, next.start());
        assertEquals("Treasure hunt", next.event().name());
    }

    @Test
    void rotatesWeeklyAndWrapsAround() {
        assertEquals("Build battle", schedule.next(launchEvent.plusSeconds(1)).event().name());
        assertEquals(Instant.parse("2027-01-09T16:00:00Z"), schedule.next(launchEvent.plusSeconds(1)).start());
        assertEquals(launchEvent, schedule.next(launchEvent).start(), "an event starting right now is still next");
        EventSchedule.Occurrence fourth = schedule.next(Instant.parse("2027-01-20T00:00:00Z"));
        assertEquals(Instant.parse("2027-01-23T16:00:00Z"), fourth.start());
        assertEquals(3, fourth.number());
        assertEquals("Treasure hunt", fourth.event().name());
        assertEquals(List.of("Treasure hunt", "Build battle", "PvP tournament", "Treasure hunt"),
                schedule.upcoming(launchEvent.minusSeconds(60), 4).stream().map(o -> o.event().name()).toList());
    }

    @Test
    void firstDateSnapsToTheRightWeekday() {
        EventSchedule fromThursday = new EventSchedule(DayOfWeek.SATURDAY, LocalTime.of(19, 0),
                ZoneId.of("Asia/Amman"), LocalDate.of(2026, 12, 31), rotation);
        assertEquals(launchEvent, fromThursday.next(Instant.EPOCH).start());
    }

    @Test
    void stagesFireOnceInTheirWindow() {
        EventSchedule.Occurrence o = schedule.next(Instant.parse("2027-01-01T00:00:00Z"));
        assertEquals(List.of(EventSchedule.Stage.DAY), EventSchedule.due(o, launchEvent.minus(Duration.ofHours(24))));
        assertEquals(List.of(EventSchedule.Stage.HOUR), EventSchedule.due(o, launchEvent.minus(Duration.ofMinutes(59))));
        assertTrue(EventSchedule.due(o, launchEvent.minus(Duration.ofMinutes(50))).isEmpty());
        assertEquals(List.of(EventSchedule.Stage.TEN_MINUTES), EventSchedule.due(o, launchEvent.minus(Duration.ofMinutes(10))));
        assertEquals(List.of(EventSchedule.Stage.START), EventSchedule.due(o, launchEvent.plusSeconds(90)));
        assertTrue(EventSchedule.due(o, launchEvent.plusSeconds(150)).isEmpty(), "too late, a restart doesn't replay it");
    }

    @Test
    void emptyRotationIsAnError() {
        assertThrows(IllegalArgumentException.class, () -> new EventSchedule(DayOfWeek.SATURDAY, LocalTime.NOON,
                ZoneId.of("UTC"), LocalDate.of(2027, 1, 2), List.of()));
    }
}
