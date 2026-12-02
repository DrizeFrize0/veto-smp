package io.github.drizefrize0.vetocore.season;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** The current season, read from config.yml. */
public record SeasonInfo(int number, String name, LocalDate endDate) {

    /** Whole days until the reset, never negative. */
    public long daysLeft(LocalDate today) {
        return Math.max(0, ChronoUnit.DAYS.between(today, endDate));
    }

    public boolean isOver(LocalDate today) {
        return !today.isBefore(endDate);
    }
}
