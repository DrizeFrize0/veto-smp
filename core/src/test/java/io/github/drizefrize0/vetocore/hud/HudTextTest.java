package io.github.drizefrize0.vetocore.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class HudTextTest {

    @Test
    void christmasFromDecemberToTenthOfJanuary() {
        assertEquals(HudText.Theme.WINTER, HudText.theme("auto", LocalDate.of(2026, 11, 30)));
        assertEquals(HudText.Theme.CHRISTMAS, HudText.theme("auto", LocalDate.of(2026, 12, 1)));
        assertEquals(HudText.Theme.CHRISTMAS, HudText.theme("auto", LocalDate.of(2027, 1, 10)));
        assertEquals(HudText.Theme.WINTER, HudText.theme("auto", LocalDate.of(2027, 1, 11)));
        assertEquals(HudText.Theme.WINTER, HudText.theme("Winter", LocalDate.of(2026, 12, 20)));
        assertEquals(HudText.Theme.CHRISTMAS, HudText.theme("christmas", LocalDate.of(2027, 6, 1)));
    }

    @Test
    void boardTitleShiftsAddUpToThePanelMaths() {
        // -2, panel top, back 129, panel bottom, -2, -1: each half is 128 px (+1 spacing), so the title is 124 px wide
        assertEquals("", HudText.board(HudText.Theme.CHRISTMAS));
        assertEquals("", HudText.board(HudText.Theme.WINTER));
    }

    @Test
    void holidayLineIsNeverEmpty() {
        assertEquals("Christmas in 17 days", HudText.holidayLine("Christmas in 17 days", 84));
        assertEquals("Season ends in 84d", HudText.holidayLine("", 84));
        assertEquals("Season ends in 0d", HudText.holidayLine(null, -3));
        assertEquals(HudText.ICON_GIFT, HudText.holidayIcon("Merry Christmas!"));
        assertEquals(HudText.ICON_SNOWFLAKE, HudText.holidayIcon(""));
    }

    @Test
    void playtime() {
        assertEquals("0m", HudText.playtime(0));
        assertEquals("12m", HudText.playtime(12 * 60 * 20));
        assertEquals("41h 12m", HudText.playtime((41 * 60 + 12) * 60 * 20L));
    }

    @Test
    void shorten() {
        assertEquals("Double XP", HudText.shorten("Double XP", 15));
        assertEquals("Double XP Sat..", HudText.shorten("Double XP Saturday", 15));
        assertEquals("No pvp..", HudText.shorten("No pvp at spawn", 9));
        assertEquals(null, HudText.shorten(null, 15));
    }
}
