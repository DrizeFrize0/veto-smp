package io.github.drizefrize0.vetocore.servervote;

import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;

/** The small rules behind server-list votes. No Bukkit here, so it's tested on its own. */
public final class VoteRules {

    private VoteRules() {
    }

    /** True if this is the same player voting on the same site again too soon (a list re-sending a vote). */
    public static boolean isRepeat(Instant last, Instant now, Duration cooldown) {
        return last != null && now.isBefore(last.plus(cooldown));
    }

    /** The calendar month a vote counts towards, in the server's time zone. */
    public static YearMonth month(Instant at, ZoneId zone) {
        return YearMonth.from(at.atZone(zone));
    }

    /** First moment of a month in the server's time zone. */
    public static Instant start(YearMonth month, ZoneId zone) {
        return month.atDay(1).atStartOfDay(zone).toInstant();
    }

    /**
     * Server lists send their own name. Keep it short and plain so it's safe in chat, Discord and the
     * console. Returns "a server list" for anything empty.
     */
    public static String cleanService(String raw) {
        if (raw == null) {
            return "a server list";
        }
        String clean = raw.replaceAll("[^A-Za-z0-9 ._-]", "").trim();
        if (clean.length() > 40) {
            clean = clean.substring(0, 40).trim();
        }
        return clean.isEmpty() ? "a server list" : clean;
    }

    public static boolean validName(String name) {
        return name != null && name.matches("[A-Za-z0-9_]{1,16}");
    }

    /** Fills a reward command. Only real Minecraft names reach the console. */
    public static String command(String template, String player, String service) {
        if (!validName(player)) {
            throw new IllegalArgumentException("Not a valid Minecraft name: " + player);
        }
        return template.replace("%player%", player).replace("%service%", cleanService(service));
    }

    /** "money and claim blocks", from what the reward commands look like. Only for the /vote text. */
    public static String rewardText(java.util.List<String> rewards) {
        boolean money = false;
        boolean blocks = false;
        for (String r : rewards) {
            String lower = r.toLowerCase(java.util.Locale.ROOT);
            money |= lower.contains("eco give");
            blocks |= lower.contains("claimblocks");
        }
        if (money && blocks) {
            return "money and claim blocks";
        }
        return money ? "money" : blocks ? "claim blocks" : "a reward";
    }
}
