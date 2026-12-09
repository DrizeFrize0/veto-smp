package io.github.drizefrize0.vetocore.admin;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Every button in /admin, as the command it runs. Plain Java so it's tested.
 *
 * The menu runs these AS THE STAFF MEMBER (player.performCommand), never as the console. So the menu
 * can't give anyone more power than their own permissions: a mod without ban rights clicks "Ban" and
 * gets "no permission", same as typing it.
 */
public final class AdminActions {

    /** Minecraft names: letters, digits, underscore, max 16. Anything else could smuggle extra words into a command. */
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    private AdminActions() {
    }

    public static boolean validName(String name) {
        return name != null && NAME.matcher(name).matches();
    }

    /** Preset reasons, so nobody types text into a command from a menu. */
    public enum Reason {
        HACKING("Hacking / cheating"),
        GRIEFING("Griefing"),
        CHAT("Chat abuse"),
        SPAM("Spam / advertising"),
        RULES("Breaking the rules");

        public final String text;

        Reason(String text) {
            this.text = text;
        }
    }

    /** One player button. {@code confirm} = asks "are you sure?" first. */
    public enum PlayerAction {
        TELEPORT("tp %s", false),
        INVSEE("invsee %s", false),
        ENDERSEE("endersee %s", false),
        WHOIS("whois %s", false),
        WARNINGS("warnings %s", false),
        ALTS("alts %s", false),
        LOOKUP("co lookup u:%s t:3d", false),
        LOGIN_INFO("authme accounts %s", false),
        PVP_OFF("pvp off %s", false),
        KICK("kick %s Kicked by staff", false),
        MUTE_1H("mute %s 1h", false),
        UNBAN("unban %s", true),
        // Login controls (AuthMe + FastLogin)
        RESET_PASSWORD("authme unregister %s", true),
        SET_PREMIUM("premium %s", true),
        SET_CRACKED("cracked %s", true),
        // Punishments with a reason
        WARN("warn %s %s", false),
        TEMPBAN_1D("tempban %s 1d %s", true),
        TEMPBAN_7D("tempban %s 7d %s", true),
        BAN("ban %s %s", true);

        final String pattern;
        public final boolean confirm;

        PlayerAction(String pattern, boolean confirm) {
            this.pattern = pattern;
            this.confirm = confirm;
        }

        /** Only looks at something, changes nothing: logged, but other staff aren't pinged. */
        public boolean lookOnly() {
            return ordinal() <= LOGIN_INFO.ordinal();
        }

        public boolean needsReason() {
            return this == WARN || this == TEMPBAN_1D || this == TEMPBAN_7D || this == BAN;
        }
    }

    /** The command (no slash) for an action on a player. Throws on a bad name so nothing odd ever runs. */
    public static String command(PlayerAction action, String name, Reason reason) {
        if (!validName(name)) {
            throw new IllegalArgumentException("Not a valid player name: " + name);
        }
        if (action.needsReason()) {
            if (reason == null) {
                throw new IllegalArgumentException(action + " needs a reason");
            }
            return String.format(Locale.ROOT, action.pattern, name, reason.text);
        }
        return String.format(Locale.ROOT, action.pattern, name);
    }

    /** Server-wide buttons. */
    public enum ServerAction {
        WHITELIST_ON("whitelist on", false),
        WHITELIST_OFF("whitelist off", true),
        END_STATUS("endgate status", false),
        END_OPEN("endgate open", true),
        END_CLOSE("endgate close", true),
        SAVE("save-all", false),
        DAY("time set day", false),
        CLEAR("weather clear", false),
        EVENTS("event list", false),
        SEASON("season", false),
        SHOWCASE_RELOAD("showcase reload", false);

        public final String command;
        public final boolean confirm;

        ServerAction(String command, boolean confirm) {
            this.command = command;
            this.confirm = confirm;
        }
    }

    /** Online players sorted by name, cut to one page. {@code page} starts at 0. */
    public static List<String> page(List<String> names, int page, int perPage) {
        List<String> sorted = names.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
        int from = Math.max(0, page) * perPage;
        if (from >= sorted.size()) {
            return List.of();
        }
        return sorted.subList(from, Math.min(sorted.size(), from + perPage));
    }

    public static int pages(int count, int perPage) {
        return Math.max(1, (count + perPage - 1) / perPage);
    }
}
