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
    void glowAndBillboard() {
        List<String> problems = new ArrayList<>();
        var out = ShowcaseSpec.parse(displays(
                "nether_block", Map.of("type", "block", "block", "magma_block", "at", List.of(0, 3, 0), "glow", "#FF5252"),
                "nether_title", Map.of("at", List.of(0, 5, 0), "text", "x", "billboard", "CENTER"),
                "plain", Map.of("at", List.of(0, 5, 0), "text", "x"),
                "bad_glow", Map.of("type", "click", "at", List.of(0, 0, 0), "command", "mayor", "glow", "#FFFFFF"),
                "bad_board", Map.of("at", List.of(0, 0, 0), "text", "x", "billboard", "sideways")), problems);
        assertEquals(2, problems.size());
        assertEquals(0xFF5252, out.get(0).glow());
        assertEquals(ShowcaseSpec.Billboard.CENTER, out.get(1).billboard());
        assertEquals(null, out.get(2).glow());
        assertEquals(ShowcaseSpec.Billboard.FIXED, out.get(2).billboard());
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

    @Test
    void clockHands() {
        assertEquals(0.0, ShowcaseSpec.handAngle(java.time.LocalTime.of(12, 0), "hour"), 1e-9);
        assertEquals(Math.PI, ShowcaseSpec.handAngle(java.time.LocalTime.of(18, 0), "hour"), 1e-9);
        assertEquals(Math.PI / 2, ShowcaseSpec.handAngle(java.time.LocalTime.of(9, 15), "minute"), 1e-9);
        // 3:30 = hour hand halfway between 3 and 4
        assertEquals(3.5 / 12 * Math.PI * 2, ShowcaseSpec.handAngle(java.time.LocalTime.of(3, 30), "hour"), 1e-9);
        List<String> problems = new ArrayList<>();
        var out = ShowcaseSpec.parse(displays(
                "clock_min", Map.of("type", "block", "block", "black_concrete", "at", List.of(0, 30, -60), "hand", "minute",
                        "hand-size", List.of(0.1, 2.8)),
                "bad_hand", Map.of("type", "text", "text", "x", "at", List.of(0, 0, 0), "hand", "hour"),
                "bad_zone", Map.of("type", "block", "block", "stone", "at", List.of(0, 0, 0), "hand", "hour", "zone", "Mars/Base")),
                problems);
        assertEquals(1, out.size());
        assertTrue(out.get(0).isHand());
        assertEquals(2.8, out.get(0).handLength());
        assertEquals("Asia/Amman", out.get(0).zone().getId());
        assertEquals(2, problems.size());
    }
}
