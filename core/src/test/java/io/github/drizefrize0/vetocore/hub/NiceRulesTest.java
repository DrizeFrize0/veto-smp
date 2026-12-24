package io.github.drizefrize0.vetocore.hub;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class NiceRulesTest {

    private static final LocalDate DAY = LocalDate.of(2027, 1, 1);

    private static NiceRules.State run(NiceRules.State s, LocalDate day, int seconds) {
        for (int i = 0; i < seconds; i++) {
            s = NiceRules.tick(s, day, 900, 8);
        }
        return s;
    }

    @Test
    void onePointPerFifteenMinutes() {
        assertEquals(0, run(NiceRules.State.NEW, DAY, 899).points());
        assertEquals(1, run(NiceRules.State.NEW, DAY, 900).points());
    }

    @Test
    void stopsAtTheDailyCapAndStartsAgainTomorrow() {
        NiceRules.State full = run(NiceRules.State.NEW, DAY, 900 * 20);
        assertEquals(8, full.points());
        NiceRules.State next = run(full, DAY.plusDays(1), 900);
        assertEquals(9, next.points());
        assertEquals(1, next.today());
    }

    @Test
    void progressSurvivesARoundTrip() {
        NiceRules.State s = run(NiceRules.State.NEW, DAY, 1000);
        assertEquals(s, NiceRules.State.parse(s.store()));
        assertEquals("13:20", NiceRules.left(s, 900));
        assertEquals(NiceRules.State.NEW, NiceRules.State.parse("rubbish"));
        assertEquals(NiceRules.State.NEW, NiceRules.State.parse(null));
    }
}
