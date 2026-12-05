package io.github.drizefrize0.vetocore.events;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Short text about the next event for the scoreboard. No Bukkit, so it's tested on its own. */
public final class EventText {

    private static final DateTimeFormatter DAY_TIME = DateTimeFormatter.ofPattern("EEE h a", Locale.ENGLISH);
    private static final DateTimeFormatter DAY_TIME_MIN = DateTimeFormatter.ofPattern("EEE h:mm a", Locale.ENGLISH);

    private EventText() {
    }

    /**
     * "LIVE" for the first hour, "in 2h 10m" under a day away, else "Sat 7 PM" in the server's zone.
     */
    public static String when(Instant start, Instant now, ZoneId zone) {
        Duration until = Duration.between(now, start);
        if (until.isNegative() || until.isZero()) {
            return "LIVE";
        }
        if (until.compareTo(Duration.ofDays(1)) < 0) {
            long minutes = Math.max(1, (until.toSeconds() + 59) / 60);
            long h = minutes / 60;
            long m = minutes % 60;
            return h == 0 ? "in " + m + "m" : m == 0 ? "in " + h + "h" : "in " + h + "h " + m + "m";
        }
        ZonedDateTime local = start.atZone(zone);
        return (local.getMinute() == 0 ? DAY_TIME : DAY_TIME_MIN).format(local);
    }
}
