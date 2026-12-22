package io.github.drizefrize0.vetocore.leaderboard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class LeaderboardTextTest {

    private static final List<LeaderboardText.Row> ROWS = List.of(
            new LeaderboardText.Row("Nulyx", 750), new LeaderboardText.Row("Steve", 45));

    @Test
    void parsesPlaceholders() {
        assertEquals(new LeaderboardText.Query("playtime", 1, "line"), LeaderboardText.parse("top_playtime_1"));
        assertEquals(new LeaderboardText.Query("coins", 10, "value"), LeaderboardText.parse("top_coins_10_value"));
        assertEquals(new LeaderboardText.Query("invites", 1, "line"), LeaderboardText.parse("top_invites_1"));
        assertNull(LeaderboardText.parse("top_playtime_11"));
        assertNull(LeaderboardText.parse("top_hugs_1"));
        assertNull(LeaderboardText.parse("top_kills_x"));
        assertNull(LeaderboardText.parse("bounty"));
    }

    @Test
    void answersWithNameAndValue() {
        assertEquals("Nulyx · 12h 30m", LeaderboardText.answer(LeaderboardText.parse("top_playtime_1"), ROWS));
        assertEquals("Steve", LeaderboardText.answer(LeaderboardText.parse("top_playtime_2_name"), ROWS));
        assertEquals("45m", LeaderboardText.answer(LeaderboardText.parse("top_playtime_2_value"), ROWS));
        assertEquals("---", LeaderboardText.answer(LeaderboardText.parse("top_playtime_3"), ROWS));
        assertEquals("", LeaderboardText.answer(LeaderboardText.parse("top_playtime_3_value"), ROWS));
    }

    @Test
    void formatsValues() {
        assertEquals("3d 4h", LeaderboardText.format("playtime", 3 * 1440 + 4 * 60 + 5));
        assertEquals("2d", LeaderboardText.format("playtime", 2 * 1440));
        assertEquals("$950", LeaderboardText.format("coins", 950.7));
        assertEquals("$12.5k", LeaderboardText.format("coins", 12_560));
        assertEquals("$3.2M", LeaderboardText.format("coins", 3_290_000));
        assertEquals("$250k", LeaderboardText.format("coins", 250_400));
        assertEquals("42", LeaderboardText.format("kills", 42));
    }

    @Test
    void holidayLineSwitchesItselfOff() {
        assertEquals("Christmas in 17 days", LeaderboardText.holiday(LocalDate.of(2026, 12, 8)));
        assertEquals("Christmas tomorrow!", LeaderboardText.holiday(LocalDate.of(2026, 12, 24)));
        assertEquals("Merry Christmas!", LeaderboardText.holiday(LocalDate.of(2026, 12, 25)));
        assertEquals("Happy New Year!", LeaderboardText.holiday(LocalDate.of(2027, 1, 2)));
        assertEquals("", LeaderboardText.holiday(LocalDate.of(2027, 1, 8)));
        assertEquals("", LeaderboardText.holiday(LocalDate.of(2027, 3, 1)));
    }
}
