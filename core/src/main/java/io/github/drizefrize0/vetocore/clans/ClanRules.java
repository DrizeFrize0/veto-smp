package io.github.drizefrize0.vetocore.clans;

import java.util.Locale;

/** Clan names, tags and limits. No Minecraft code, so it's unit tested. Replaces SimpleClans (jado's pick, 8 Dec). */
public final class ClanRules {

    public record Settings(double fee, int maxMembers, int inviteMinutes, boolean friendlyFire) {
    }

    private ClanRules() {
    }

    /** Null when fine, else what's wrong. Tags are 2-5 letters/digits, shown in chat and on the scoreboard. */
    public static String checkTag(String tag) {
        if (tag == null || !tag.matches("[A-Za-z0-9]{2,5}")) {
            return "A clan tag is 2 to 5 letters or numbers, like VETO.";
        }
        return null;
    }

    /** Null when fine. Names are 3-24 characters: letters, numbers, spaces, ' and -. */
    public static String checkName(String name) {
        if (name == null || !name.matches("[A-Za-z0-9 '\\-]{3,24}") || name.isBlank() || !name.equals(name.strip())) {
            return "A clan name is 3 to 24 letters, numbers or spaces.";
        }
        return null;
    }

    /** Tags compare without case, so VETO and veto are the same clan. */
    public static String key(String tag) {
        return tag.toUpperCase(Locale.ROOT);
    }

    public static boolean full(int members, Settings s) {
        return members >= s.maxMembers();
    }

    public static boolean inviteValid(long sentAtMillis, long nowMillis, Settings s) {
        return nowMillis - sentAtMillis <= s.inviteMinutes() * 60_000L;
    }
}
