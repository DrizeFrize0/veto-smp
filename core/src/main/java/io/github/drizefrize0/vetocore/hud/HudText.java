package io.github.drizefrize0.vetocore.hud;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.Locale;

/**
 * Placeholders for the resource-pack scoreboard and tab list (resourcepack/hud.py draws the pictures).
 * No Minecraft code, so it's unit tested.
 *
 * <ul>
 *   <li>%vetocore_hud_board%: the scoreboard title: the framed panel picture, shifted to line up with
 *       Minecraft's box. Christmas from 1 December to 10 January, plain winter the rest of the year.</li>
 *   <li>%vetocore_hud_tab% and %vetocore_hud_tab_footer%: the tab list banner and the strip under it.</li>
 *   <li>%vetocore_hud_holiday_icon% and %vetocore_hud_holiday%: gift + Christmas countdown in the
 *       holidays, snowflake + "Season ends in 84d" otherwise. Never empty, because TAB hides a line
 *       that is only an empty placeholder and the panel picture expects a fixed number of lines.</li>
 *   <li>%vetocore_playtime%: "41h 12m".</li>
 *   <li>%vetocore_&lt;any&gt;_short%: any VetoCore placeholder cut to fit the panel ("Double XP Sat..").</li>
 * </ul>
 */
public final class HudText {

    /** Font characters, see resourcepack/hud.py. */
    // Pictures over 256 px are split in two glyphs by resourcepack/build.py (Minecraft can't draw bigger ones).
    public static final String BOARD_CHRISTMAS = "";
    private static final String BOARD_CHRISTMAS_LOW = "";
    private static final String BOARD_WINTER_LOW = "";
    private static final String TAB_CHRISTMAS_RIGHT = "";
    private static final String TAB_WINTER_RIGHT = "";
    private static final String FOOTER_CHRISTMAS_RIGHT = "";
    private static final String FOOTER_WINTER_RIGHT = "";
    /** Back 129 px: under the top half of the panel (128 px + 1 spacing). */
    private static final String LEFT_129 = "";
    public static final String BOARD_WINTER = "";
    public static final String TAB_CHRISTMAS = "";
    public static final String TAB_WINTER = "";
    public static final String FOOTER_CHRISTMAS = "";
    public static final String FOOTER_WINTER = "";
    public static final String ICON_GIFT = "";
    public static final String ICON_SNOWFLAKE = "";
    /** Space font (menus.py): move 1 px left, 2 px left. */
    private static final String LEFT_1 = "";
    private static final String LEFT_2 = "";

    public enum Theme { CHRISTMAS, WINTER }

    private HudText() {
    }

    /** "auto" picks by date; "christmas" or "winter" force one. */
    public static Theme theme(String setting, LocalDate today) {
        String s = setting == null ? "auto" : setting.trim().toLowerCase(Locale.ROOT);
        if (s.equals("christmas")) {
            return Theme.CHRISTMAS;
        }
        if (s.equals("winter")) {
            return Theme.WINTER;
        }
        MonthDay d = MonthDay.from(today);
        boolean holidays = d.getMonthValue() == 12 || !d.isAfter(MonthDay.of(1, 10));
        return holidays ? Theme.CHRISTMAS : Theme.WINTER;
    }

    /**
     * The scoreboard title: move 2 left, the panel (128 px + 1 spacing), move 3 left, so the title
     * counts as 124 px wide: exactly the widest line allowed. See the maths in resourcepack/hud.py.
     */
    public static String board(Theme theme) {
        String panel = theme == Theme.CHRISTMAS ? BOARD_CHRISTMAS + LEFT_129 + BOARD_CHRISTMAS_LOW
                : BOARD_WINTER + LEFT_129 + BOARD_WINTER_LOW;
        return LEFT_2 + LEFT_2 + LEFT_1 + panel;   // 3 px further left than before so it isn't cut at the screen edge
    }

    public static String tab(Theme theme) {
        return theme == Theme.CHRISTMAS ? TAB_CHRISTMAS + LEFT_1 + TAB_CHRISTMAS_RIGHT : TAB_WINTER + LEFT_1 + TAB_WINTER_RIGHT;
    }

    public static String tabFooter(Theme theme) {
        return theme == Theme.CHRISTMAS ? FOOTER_CHRISTMAS + LEFT_1 + FOOTER_CHRISTMAS_RIGHT
                : FOOTER_WINTER + LEFT_1 + FOOTER_WINTER_RIGHT;
    }

    public static String holidayIcon(String holiday) {
        return holiday == null || holiday.isEmpty() ? ICON_SNOWFLAKE : ICON_GIFT;
    }

    /** The holiday text, or the season countdown when there's no holiday. */
    public static String holidayLine(String holiday, long seasonDaysLeft) {
        if (holiday != null && !holiday.isEmpty()) {
            return holiday;
        }
        return "Season ends in " + Math.max(0, seasonDaysLeft) + "d";
    }

    /** Ticks of play (Statistic.PLAY_ONE_MINUTE counts ticks) as "41h 12m", "12m" under an hour. */
    public static String playtime(long ticks) {
        long minutes = Math.max(0, ticks) / 20 / 60;
        long h = minutes / 60;
        long m = minutes % 60;
        return h == 0 ? m + "m" : h + "h " + m + "m";
    }

    /** Cuts text to max characters, ending in ".." when cut. */
    public static String shorten(String text, int max) {
        if (text == null) {
            return null;
        }
        int limit = Math.max(3, max);
        if (text.codePointCount(0, text.length()) <= limit) {
            return text;
        }
        int end = text.offsetByCodePoints(0, limit - 2);
        return text.substring(0, end).stripTrailing() + "..";
    }
}
