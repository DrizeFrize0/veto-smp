package io.github.drizefrize0.vetocore.leaderboard;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

/**
 * Text for the spawn leaderboards and the holiday line. No Minecraft code, so it's unit tested.
 *
 * Placeholders: %vetocore_top_&lt;board&gt;_&lt;n&gt;% = "Nulyx · 12h 30m", with _name or _value on the end for
 * just one part. Boards: playtime, kills (player kills), mobs, deaths, mined, coins, invites. n is 1 to 10.
 */
public final class LeaderboardText {

    public record Row(String name, double value) {
    }

    /** What a placeholder asks for: board, rank (1-based) and which part. Null if it isn't a top_ placeholder. */
    public record Query(String board, int rank, String part) {
    }

    public static final List<String> BOARDS = List.of("playtime", "kills", "mobs", "deaths", "mined", "coins", "invites");

    private LeaderboardText() {
    }

    public static Query parse(String key) {
        if (!key.startsWith("top_")) {
            return null;
        }
        String[] p = key.substring(4).split("_");
        if (p.length < 2 || p.length > 3 || !BOARDS.contains(p[0])) {
            return null;
        }
        int rank;
        try {
            rank = Integer.parseInt(p[1]);
        } catch (NumberFormatException e) {
            return null;
        }
        String part = p.length == 3 ? p[2] : "line";
        if (rank < 1 || rank > 10 || !(part.equals("line") || part.equals("name") || part.equals("value"))) {
            return null;
        }
        return new Query(p[0], rank, part);
    }

    /** The answer for a query: an empty slot shows "---" so the hologram keeps its shape. */
    public static String answer(Query q, List<Row> rows) {
        if (q.rank() > rows.size()) {
            return q.part().equals("value") ? "" : "---";
        }
        Row row = rows.get(q.rank() - 1);
        String value = format(q.board(), row.value());
        return switch (q.part()) {
            case "name" -> row.name();
            case "value" -> value;
            default -> row.name() + " · " + value;
        };
    }

    public static String format(String board, double value) {
        long v = (long) Math.floor(value);
        return switch (board) {
            case "playtime" -> playtime(v);
            case "coins" -> "$" + compact(value);
            case "mined" -> compact(value);
            default -> Long.toString(v);
        };
    }

    /** Minutes as "45m", "12h 30m", "3d 4h". */
    static String playtime(long minutes) {
        if (minutes < 60) {
            return minutes + "m";
        }
        long hours = minutes / 60;
        if (hours < 24) {
            long m = minutes % 60;
            return m == 0 ? hours + "h" : hours + "h " + m + "m";
        }
        long h = hours % 24;
        return h == 0 ? hours / 24 + "d" : hours / 24 + "d " + h + "h";
    }

    /** 950, 12.5k, 3.2M. */
    static String compact(double value) {
        if (value < 1000) {
            return Long.toString((long) Math.floor(value));
        }
        String[] units = {"k", "M", "B"};
        double v = value;
        int u = -1;
        while (v >= 1000 && u < units.length - 1) {
            v /= 1000;
            u++;
        }
        String n = v >= 100 ? String.format(Locale.ROOT, "%.0f", Math.floor(v))
                : String.format(Locale.ROOT, "%.1f", Math.floor(v * 10) / 10);
        if (n.endsWith(".0")) {
            n = n.substring(0, n.length() - 2);
        }
        return n + units[u];
    }

    /**
     * The holiday line for the scoreboard: a Christmas countdown in December, New Year after that,
     * empty the rest of the year (so the theme switches itself off).
     */
    public static String holiday(LocalDate today) {
        LocalDate christmas = LocalDate.of(today.getYear(), 12, 25);
        if (today.getMonthValue() == 12 && today.isBefore(christmas)) {
            long days = ChronoUnit.DAYS.between(today, christmas);
            return days == 1 ? "Christmas tomorrow!" : "Christmas in " + days + " days";
        }
        if (today.getMonthValue() == 12 && today.getDayOfMonth() <= 26) {
            return "Merry Christmas!";
        }
        if (today.getMonthValue() == 12 || today.getMonthValue() == 1 && today.getDayOfMonth() <= 7) {
            return "Happy New Year!";
        }
        return "";
    }
}
