package io.github.drizefrize0.vetocore.setup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BlendMathTest {

    @Test
    void slopeStartsAtHubAndEndsAtHill() {
        int w = BlendMath.width(40);
        assertEquals(BlendMath.MAX_WIDTH, w);              // 40 up needs 68, capped
        assertEquals(93, BlendMath.height(93, 133, 0, w, 2));
        assertEquals(133, BlendMath.height(93, 133, w, w, 2));
        int prev = 93;
        for (int d = 1; d <= w; d++) {           // never climbs more than 2 blocks per step (no cliffs)
            int h = BlendMath.height(93, 133, d, w, 0);
            assertTrue(h - prev <= 2, "step at " + d);
            prev = h;
        }
    }

    @Test
    void smallGapsStillGetAGentleRing() {
        assertEquals(BlendMath.MIN_WIDTH, BlendMath.width(2));
        assertEquals(BlendMath.MIN_WIDTH, BlendMath.width(-3));
    }

    @Test
    void noiseStaysInRange() {
        for (int i = -200; i < 200; i += 7) {
            double n = BlendMath.noise(i, i * 3, 42L);
            assertTrue(n >= -1.0001 && n <= 1.0001);
        }
    }
}
