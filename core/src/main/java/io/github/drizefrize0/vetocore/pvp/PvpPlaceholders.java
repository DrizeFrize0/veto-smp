package io.github.drizefrize0.vetocore.pvp;

import java.time.Clock;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

/**
 * PlaceholderAPI placeholders for TAB and the scoreboard:
 * %vetocore_pvp% = "ON", "OFF" or "⚔ 12s" while in combat, %vetocore_combat% = seconds left (0 = not in combat).
 * Anything else (like %vetocore_event%) is asked of {@code extra}, which returns null for unknown names.
 * Only loaded when PlaceholderAPI is installed.
 */
public final class PvpPlaceholders extends PlaceholderExpansion {

    private final PvpRules rules;
    private final Clock clock;
    private final String version;
    private final java.util.function.BiFunction<OfflinePlayer, String, String> extra;

    public PvpPlaceholders(PvpRules rules, Clock clock, String version, java.util.function.BiFunction<OfflinePlayer, String, String> extra) {
        this.rules = rules;
        this.clock = clock;
        this.version = version;
        this.extra = extra;
    }

    /** Registers the placeholders. Call only when PlaceholderAPI is enabled. */
    public static void hook(PvpRules rules, Clock clock, String version, java.util.function.BiFunction<OfflinePlayer, String, String> extra) {
        new PvpPlaceholders(rules, clock, version, extra).register();
    }

    @Override
    public String getIdentifier() {
        return "vetocore";
    }

    @Override
    public String getAuthor() {
        return "DrizeFrize0";
    }

    @Override
    public String getVersion() {
        return version;
    }

    @Override
    public boolean persist() {
        return true; // survive /papi reload
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        String key = params.toLowerCase(java.util.Locale.ROOT);
        if (!key.equals("pvp") && !key.equals("combat")) {
            return extra.apply(player, key);
        }
        if (player == null) {
            return "";
        }
        long combat = rules.tagSecondsLeft(player.getUniqueId(), clock.instant());
        return switch (key) {
            case "pvp" -> combat > 0 ? "⚔ " + combat + "s" : rules.isOn(player.getUniqueId()) ? "ON" : "OFF";
            case "combat" -> Long.toString(combat);
            default -> null;
        };
    }
}
