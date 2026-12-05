package io.github.drizefrize0.vetocore.vote;

import io.github.drizefrize0.vetocore.events.EventSchedule;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * When the weekly Veto Vote opens and closes on its own (jado's pick, 5 Dec: the result drops right
 * after the Saturday event). A vote closes {@code closeAfter} after the start of the first event that
 * follows it, and a new one opens on {@code openDay} at {@code openTime}. Pure logic, unit tested.
 */
public final class VoteTimer {

    /** How long after the open time an automatic vote may still start (if the server was down). */
    public static final Duration OPEN_WINDOW = Duration.ofHours(24);

    public record Settings(boolean auto, DayOfWeek openDay, LocalTime openTime, Duration closeAfter, int options,
                           List<String> pool) {
    }

    private VoteTimer() {
    }

    /** When a vote opened at {@code opened} closes: after the first event still running or to come. */
    public static Instant closeAt(EventSchedule schedule, Instant opened, Duration closeAfter) {
        return schedule.next(opened.minus(closeAfter)).start().plus(closeAfter);
    }

    public static boolean closeDue(EventSchedule schedule, Instant opened, Duration closeAfter, Instant now) {
        return !now.isBefore(closeAt(schedule, opened, closeAfter));
    }

    /** The latest open time at or before {@code now}. */
    public static Instant lastOpen(Instant now, ZoneId zone, DayOfWeek day, LocalTime time) {
        ZonedDateTime local = now.atZone(zone);
        ZonedDateTime candidate = local.with(TemporalAdjusters.previousOrSame(day)).with(time);
        if (candidate.isAfter(local)) {
            candidate = candidate.minusWeeks(1);
        }
        return candidate.toInstant();
    }

    /** True once per week: inside the open window and no automatic vote has opened since the open time. */
    public static boolean openDue(Instant now, Instant lastOpen, Instant lastAutoOpen) {
        boolean inWindow = !now.isBefore(lastOpen) && now.isBefore(lastOpen.plus(OPEN_WINDOW));
        return inWindow && (lastAutoOpen == null || lastAutoOpen.isBefore(lastOpen));
    }

    /** Picks {@code count} different options from the pool, the same way for the same seed (the week). */
    public static List<String> pick(List<String> pool, int count, long seed) {
        List<String> unique = new ArrayList<>(pool.stream().map(String::trim).filter(s -> !s.isEmpty()).distinct().toList());
        Collections.shuffle(unique, new Random(seed));
        int n = Math.max(VetoVote.MIN_OPTIONS, Math.min(Math.min(count, VetoVote.MAX_OPTIONS), unique.size()));
        return unique.size() < VetoVote.MIN_OPTIONS ? List.of() : List.copyOf(unique.subList(0, n));
    }
}
