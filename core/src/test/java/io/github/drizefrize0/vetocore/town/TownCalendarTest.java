package io.github.drizefrize0.vetocore.town;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

class TownCalendarTest {

    final TownCalendar.Settings s = new TownCalendar.Settings(TownTest.AMMAN, List.of(1, 8, 15, 22), LocalTime.NOON,
            Duration.ofHours(48), 22, 26);

    @Test
    void phases() {
        assertEquals(TownCalendar.Phase.NONE, TownCalendar.phase(TownTest.at(2, 21, 23), s));
        assertEquals(TownCalendar.Phase.SIGNATURES, TownCalendar.phase(TownTest.at(2, 22, 0), s));
        assertEquals(TownCalendar.Phase.VOTING, TownCalendar.phase(TownTest.at(2, 26, 0), s));
        assertEquals(TownTest.at(3, 1, 0), TownCalendar.phaseEnds(TownTest.at(2, 27, 5), s));
        assertEquals(TownTest.at(2, 26, 0), TownCalendar.phaseEnds(TownTest.at(2, 23, 5), s));
    }

    @Test
    void draws() {
        assertEquals(List.of(TownTest.at(2, 1, 12), TownTest.at(2, 8, 12), TownTest.at(2, 15, 12), TownTest.at(2, 22, 12)),
                TownCalendar.ruleDraws(YearMonth.of(2027, 2), s));
    }

    @Test
    void left() {
        assertEquals("2d 4h", TownCalendar.left(TownTest.at(1, 3, 4), TownTest.at(1, 1, 0)));
        assertEquals("0m", TownCalendar.left(TownTest.at(1, 1, 0), TownTest.at(1, 3, 4)));
    }
}
