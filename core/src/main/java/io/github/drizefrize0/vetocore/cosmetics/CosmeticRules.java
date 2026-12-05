package io.github.drizefrize0.vetocore.cosmetics;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The cosmetic shop (jado's pick, 5 Dec, one of three money sinks): particle trails, name colours,
 * chat tags and hats, all bought with in-game money and none of them pay-to-win. Pure logic, unit tested.
 *
 * Name colours and tags are LuckPerms meta on the player at priority {@link #PRIORITY}. LuckPerms shows
 * them because configure.py sets meta-formatting to stack the rank prefix with the player's own
 * (prefix: highest_inherited + highest_own), so a colour code there colours the name.
 */
public final class CosmeticRules {

    public enum Kind {
        TRAIL("Trails", "trails"), COLOUR("Name colours", "colours"), TAG("Chat tags", "tags"), HAT("Hats", "hats");

        public final String title;
        public final String configKey;

        Kind(String title, String configKey) {
            this.title = title;
            this.configKey = configKey;
        }
    }

    /** value = particle name (trail), #RRGGBB (colour), tag text (tag) or unused (hat). */
    public record Def(Kind kind, String id, String name, long price, String value, String hex) {
    }

    public static final int PRIORITY = 200;
    private static final Pattern HEX = Pattern.compile("#[0-9A-Fa-f]{6}");
    private static final Pattern ID = Pattern.compile("[a-z0-9_]{1,32}");
    private static final Pattern TAG_TEXT = Pattern.compile("[\\p{L}\\p{N} ❄★✦♥☀☾⚔_'-]{1,16}");

    private CosmeticRules() {
    }

    /** Null if the definition is fine, else what's wrong (logged when config.yml is read). */
    public static String check(Def d) {
        if (!ID.matcher(d.id()).matches()) {
            return "id must be a-z, 0-9 or _";
        }
        if (d.price() < 0) {
            return "price can't be negative";
        }
        return switch (d.kind()) {
            case TRAIL -> d.value() == null || d.value().isBlank() ? "needs a particle" : null;
            case COLOUR -> validHex(d.hex()) ? null : "needs hex: '#RRGGBB'";
            case TAG -> !validHex(d.hex()) ? "needs hex: '#RRGGBB'"
                    : d.value() == null || !TAG_TEXT.matcher(d.value()).matches() ? "text must be 1-16 letters, numbers or ❄★✦♥☀☾⚔" : null;
            case HAT -> null;
        };
    }

    public static boolean validHex(String hex) {
        return hex != null && HEX.matcher(hex).matches();
    }

    /** LuckPerms prefix that colours the name: "&#4FC3F7". */
    public static String colourPrefix(Def d) {
        return "&" + d.hex().toUpperCase(Locale.ROOT);
    }

    /** LuckPerms suffix after the name: " &#4FC3F7❄ Frosty". */
    public static String tagSuffix(Def d) {
        return " &" + d.hex().toUpperCase(Locale.ROOT) + d.value();
    }

    /** The console command that sets (or, with def null, clears) the player's colour or tag. */
    public static String[] luckPermsCommands(String player, Kind kind, Def def) {
        String type = kind == Kind.COLOUR ? "prefix" : "suffix";
        String clear = "lp user " + player + " meta remove" + type + " " + PRIORITY;
        if (def == null) {
            return new String[] {clear};
        }
        String value = kind == Kind.COLOUR ? colourPrefix(def) : tagSuffix(def);
        return new String[] {clear, "lp user " + player + " meta set" + type + " " + PRIORITY + " \"" + value + "\""};
    }

    public static String money(long amount) {
        return "$" + String.format(Locale.ROOT, "%,d", amount);
    }
}
