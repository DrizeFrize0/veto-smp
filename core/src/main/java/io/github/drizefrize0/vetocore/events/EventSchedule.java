package io.github.drizefrize0.vetocore.events;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

/**
 * The weekly event calendar: one event a week on a fixed day and time, rotating through a list.
 * Week 0 is the first event date. Pure logic, no Minecraft, so it's unit tested.
 */
public final class EventSchedule {

    /** One event type, e.g. "Build battle". */
    public record Event(String name, String description) {
    }

    /** A dated event: the {@code number}th weekly event (0 = the first one). */
    public record Occurrence(Instant start, long number, Event event) {
    }

    /** Reminders, with how long before the start each one fires. */
    public enum Stage {
        DAY(Duration.ofHours(24)), HOUR(Duration.ofHours(1)), TEN_MINUTES(Duration.ofMinutes(10)), START(Duration.ZERO);

        public final Duration before;

        Stage(Duration before) {
            this.before = before;
        }
    }

    /** A stage fires if we notice it within this long after its time (so a restart doesn't replay old ones). */
    static final Duration WINDOW = Duration.ofMinutes(2);

    private final DayOfWeek day;
    private final LocalTime time;
    private final ZoneId zone;
    private final LocalDate first;
    private final List<Event> rotation;

    public EventSchedule(DayOfWeek day, LocalTime time, ZoneId zone, LocalDate first, List<Event> rotation) {
        if (rotation.isEmpty()) {
            throw new IllegalArgumentException("events.rotation is empty");
        }
        this.day = day;
        this.time = time;
        this.zone = zone;
        // The first event is on the first matching weekday on or after the configured date.
        this.first = first.with(TemporalAdjusters.nextOrSame(day));
        this.rotation = List.copyOf(rotation);
    }

    public ZoneId zone() {
        return zone;
    }

    public List<Event> rotation() {
        return rotation;
    }

    /** The next event that starts at or after {@code from}. */
    public Occurrence next(Instant from) {
        ZonedDateTime firstStart = ZonedDateTime.of(first, time, zone);
        long weeks = 0;
        if (from.isAfter(firstStart.toInstant())) {
            weeks = ChronoUnit.WEEKS.between(firstStart, from.atZone(zone));
            if (start(weeks).isBefore(from)) {
                weeks++;
            }
        }
        return occurrence(weeks);
    }

    /** The next {@code count} events starting at or after {@code from}. */
    public List<Occurrence> upcoming(Instant from, int count) {
        Occurrence next = next(from);
        List<Occurrence> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(occurrence(next.number() + i));
        }
        return list;
    }

    /** Stages of this event that are due right now (their time passed less than {@link #WINDOW} ago). */
    public static List<Stage> due(Occurrence occurrence, Instant now) {
        List<Stage> due = new ArrayList<>();
        for (Stage stage : Stage.values()) {
            Instant at = occurrence.start().minus(stage.before);
            if (!now.isBefore(at) && now.isBefore(at.plus(WINDOW))) {
                due.add(stage);
            }
        }
        return due;
    }

    private Occurrence occurrence(long weeks) {
        return new Occurrence(start(weeks), weeks, rotation.get((int) (weeks % rotation.size())));
    }

    private Instant start(long weeks) {
        // Add weeks to the local date, then attach the time: stays at 7 PM even across clock changes.
        return ZonedDateTime.of(first.plusWeeks(weeks), time, zone).toInstant();
    }
}
