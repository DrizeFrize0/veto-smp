package io.github.drizefrize0.vetocore.showcase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ShowcaseSpecTest {

    private static Map<String, Object> displays(Object... pairs) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            m.put((String) pairs[i], pairs[i + 1]);
        }
        return m;
    }

    @Test
    void readsATextDisplayWithDefaults() {
        List<String> problems = new ArrayList<>();
        var out = ShowcaseSpec.parse(displays("board", Map.of("at", List.of(1.5, 2, -3.0),
                "text", List.of("<b>HI", "%vetocore_mayor%"), "refresh", 60)), problems);
        assertEquals(List.of(), problems);
        var e = out.get(0);
        assertEquals(ShowcaseSpec.Type.TEXT, e.type());
        assertEquals(1.5, e.x());
        assertEquals(2.0, e.y());
        assertEquals(-3.0, e.z());
        assertEquals(List.of("<b>HI", "%vetocore_mayor%"), e.text());
        assertEquals(60, e.refreshSeconds());
        assertEquals(0x00000000, e.background());
        assertEquals(ShowcaseSpec.Align.CENTER, e.align());
        assertEquals(-1, e.brightness());
    }

    @Test
    void skipsBadEntriesButKeepsGoodOnes() {
        List<String> problems = new ArrayList<>();
        var out = ShowcaseSpec.parse(displays(
                "Bad-Id", Map.of("at", List.of(0, 0, 0), "text", "x"),
                "no_at", Map.of("text", "x"),
                "no_item", Map.of("type", "item", "at", List.of(0, 0, 0)),
                "click_me", Map.of("type", "click", "at", List.of(0, 0, 0), "command", "mayor", "size", List.of(2, 3)),
                "icon", Map.of("type", "item", "item", "clock", "at", List.of(0, 1, 0), "spin", 8)), problems);
        assertEquals(3, problems.size());
        assertEquals(2, out.size());
        assertEquals(2.0, out.get(0).width());
        assertEquals(3.0, out.get(0).height());
        assertTrue(out.get(1).animated());
    }

    @Test
    void backgroundColours() {
        assertEquals(0xFF112233, ShowcaseSpec.argb("#112233"));
        assertEquals(0x40000000, ShowcaseSpec.argb("#40000000"));
    }

    @Test
    void spinGoesRoundOncePerPeriod() {
        assertEquals(0f, ShowcaseSpec.spinAngle(0, 8), 1e-6);
        assertEquals((float) Math.PI, ShowcaseSpec.spinAngle(80, 8), 1e-5);   // 4 s of an 8 s turn
        assertEquals(0f, ShowcaseSpec.spinAngle(160, 8), 1e-5);
        assertEquals(0f, ShowcaseSpec.spinAngle(123, 0));
    }

    @Test
    void bobStaysInsideItsAmplitude() {
        for (long t = 0; t < 200; t += 7) {
            assertTrue(Math.abs(ShowcaseSpec.bobOffset(t, 0.1)) <= 0.1 + 1e-9);
        }
        assertEquals(0, ShowcaseSpec.bobOffset(50, 0));
    }
}
