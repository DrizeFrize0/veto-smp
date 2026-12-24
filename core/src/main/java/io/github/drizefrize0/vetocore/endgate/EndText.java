package io.github.drizefrize0.vetocore.endgate;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;

/** The one line about the End that the gate, the notice and %vetocore_end_status% share. Unit tested. */
public final class EndText {

    private EndText() {
    }

    /** opensAt: ISO date-time with offset, or empty when there's no date yet. */
    public static String status(boolean open, String opensAt, Instant now) {
        if (open) {
            return "Open: find a stronghold";
        }
        Instant at;
        try {
            at = opensAt == null || opensAt.isBlank() ? null : OffsetDateTime.parse(opensAt.trim()).toInstant();
        } catch (DateTimeParseException e) {
            at = null;
        }
        if (at == null) {
            return "Sealed until the live opening";
        }
        long minutes = Duration.between(now, at).toMinutes();
        if (minutes < 1) {
            return "Opening any moment now";
        }
        long d = minutes / 1440, h = minutes / 60 % 24, m = minutes % 60;
        return "Opens in " + (d > 0 ? d + "d " + h + "h" : h > 0 ? h + "h " + m + "m" : m + "m");
    }
}
