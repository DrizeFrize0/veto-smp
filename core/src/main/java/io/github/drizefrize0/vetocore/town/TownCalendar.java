package io.github.drizefrize0.vetocore.town;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * The town's monthly calendar, in the server's time zone (Amman):
 * <pre>
 *   day 1, 8, 15, 22 at 12:00   a new rule is announced; it goes live 48h later unless the mayor vetoes it
 *   day 22 - 25                 nominations: candidates collect signatures and campaign
 *   day 26 - end of month       voting
 *   the 1st at 00:00            the winner becomes mayor, last month's rules end
 * </pre>
 * Pure date maths, unit tested.
 */
public final class TownCalendar {

    public enum Phase {
        NONE("none"), SIGNATURES("signatures"), VOTING("voting");

        public final String key;

        Phase(String key) {
            this.key = key;
        }
    }

    public record Settings(ZoneId zone, List<Integer> ruleDays, LocalTime ruleTime, Duration vetoWindow,
                           int nominationsDay, int votingDay) {
    }

    private TownCalendar() {
    }

    public static YearMonth month(Instant now, ZoneId zone) {
        return YearMonth.from(now.atZone(zone));
    }

    public static Instant monthStart(YearMonth month, ZoneId zone) {
        return month.atDay(1).atStartOfDay(zone).toInstant();
    }

    public static Phase phase(Instant now, Settings s) {
        ZonedDateTime local = now.atZone(s.zone());
        int day = local.getDayOfMonth();
        if (day >= clampDay(local, s.votingDay())) {
            return Phase.VOTING;
        }
        if (day >= clampDay(local, s.nominationsDay())) {
            return Phase.SIGNATURES;
        }
        return Phase.NONE;
    }

    /** When the current phase ends: nominations open, voting opens, or the month (and election) ends. */
    public static Instant phaseEnds(Instant now, Settings s) {
        ZonedDateTime local = now.atZone(s.zone());
        YearMonth month = YearMonth.from(local);
        return switch (phase(now, s)) {
            case NONE -> month.atDay(clampDay(local, s.nominationsDay())).atStartOfDay(s.zone()).toInstant();
            case SIGNATURES -> month.atDay(clampDay(local, s.votingDay())).atStartOfDay(s.zone()).toInstant();
            case VOTING -> monthStart(month.plusMonths(1), s.zone());
        };
    }

    /** This month's rule announcement times, in order. Days past the month's end move to its last day. */
    public static List<Instant> ruleDraws(YearMonth month, Settings s) {
        List<Instant> out = new ArrayList<>();
        for (int day : s.ruleDays()) {
            int d = Math.max(1, Math.min(day, month.lengthOfMonth()));
            out.add(month.atDay(d).atTime(s.ruleTime()).atZone(s.zone()).toInstant());
        }
        out.sort(null);
        return out;
    }

    /** "2d 4h", "3h 10m", "5m". */
    public static String left(Instant until, Instant now) {
        long minutes = Math.max(0, Duration.between(now, until).toMinutes());
        if (minutes >= 24 * 60) {
            return minutes / (24 * 60) + "d " + (minutes % (24 * 60)) / 60 + "h";
        }
        return minutes >= 60 ? minutes / 60 + "h " + minutes % 60 + "m" : minutes + "m";
    }

    private static int clampDay(ZonedDateTime local, int day) {
        return Math.max(1, Math.min(day, YearMonth.from(local).lengthOfMonth()));
    }
}
