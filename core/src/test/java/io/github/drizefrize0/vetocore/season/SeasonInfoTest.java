package io.github.drizefrize0.vetocore.season;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class SeasonInfoTest {

    private final SeasonInfo season = new SeasonInfo(1, "Season 1", LocalDate.of(2027, 4, 15));

    @Test
    void countsDaysUntilReset() {
        assertEquals(103, season.daysLeft(LocalDate.of(2027, 1, 2)));
        assertEquals(1, season.daysLeft(LocalDate.of(2027, 4, 14)));
        assertFalse(season.isOver(LocalDate.of(2027, 4, 14)));
    }

    @Test
    void neverGoesNegativeAfterReset() {
        assertEquals(0, season.daysLeft(LocalDate.of(2027, 5, 1)));
        assertTrue(season.isOver(LocalDate.of(2027, 4, 15)));
    }
}
