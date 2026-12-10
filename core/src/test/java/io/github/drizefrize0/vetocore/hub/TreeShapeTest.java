package io.github.drizefrize0.vetocore.hub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TreeShapeTest {

    @Test
    void sparklesSitJustOutsideTheBranches() {
        double[] bottom = TreeShape.onTree(0, 0);
        assertEquals(4.0, bottom[1]);
        assertEquals(18.7, bottom[0], 1e-9);              // garland radius 18.1 + 0.6 outside
        double[] top = TreeShape.onTree(1, Math.PI / 2);
        assertEquals(44.0, top[1]);
        assertTrue(Math.abs(top[2] - 2.2) < 1e-9);
        assertEquals(5, TreeShape.COLOURS.length);
    }
}
