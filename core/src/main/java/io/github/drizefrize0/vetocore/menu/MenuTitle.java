package io.github.drizefrize0.vetocore.menu;

/**
 * Builds a chest title that draws the Veto menu background from the resource pack
 * (resourcepack/menus.py). Plain Java so the pixel maths is tested.
 *
 * The title normally starts 8 px in. We move left 8, draw the 176 px picture (which moves us
 * 177 px right), move left 169 to get back to 8, then write the title.
 */
public final class MenuTitle {

    public static final char BG_3_ROWS = '';
    public static final char BG_6_ROWS = '';

    private MenuTitle() {
    }

    /** Characters that move the text cursor by the given pixels (negative = left), from the pack's space font. */
    public static String move(int pixels) {
        StringBuilder out = new StringBuilder();
        int left = Math.abs(pixels);
        char base = pixels < 0 ? '' : '';
        for (int bit = 7; bit >= 0; bit--) {
            int size = 1 << bit;
            while (left >= size) {
                out.append((char) (base + bit));
                left -= size;
            }
        }
        return out.toString();
    }

    /** Background part of the title for a chest with this many rows (3 or 6), or "" if there's no picture for it. */
    public static String background(int rows) {
        char bg = rows == 3 ? BG_3_ROWS : rows == 6 ? BG_6_ROWS : 0;
        return bg == 0 ? "" : move(-8) + bg + move(-169);
    }
}
