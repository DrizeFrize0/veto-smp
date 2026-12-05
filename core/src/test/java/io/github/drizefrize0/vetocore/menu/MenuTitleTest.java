package io.github.drizefrize0.vetocore.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MenuTitleTest {

    /** Mirrors the advances in resourcepack/menus.py. */
    private static int width(String s) {
        int total = 0;
        for (char c : s.toCharArray()) {
            if (c >= '' && c <= '') {
                total -= 1 << (c - '');
            } else if (c >= '' && c <= '') {
                total += 1 << (c - '');
            } else if (c == MenuTitle.BG_3_ROWS || c == MenuTitle.BG_6_ROWS) {
                total += 177; // 176 px picture + 1 px gap
            }
        }
        return total;
    }

    @Test
    void movesAddUp() {
        assertEquals(-169, width(MenuTitle.move(-169)));
        assertEquals(37, width(MenuTitle.move(37)));
        assertEquals("", MenuTitle.move(0));
    }

    @Test
    void titleEndsWhereVanillaStarts() {
        // the title starts 8 px in; after the background it must be back at 8 px (so 0 net movement)
        assertEquals(0, width(MenuTitle.background(6)));
        assertEquals(0, width(MenuTitle.background(3)));
        assertEquals("", MenuTitle.background(4));
    }
}
