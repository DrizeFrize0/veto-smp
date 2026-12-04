package io.github.drizefrize0.vetocore.punish;

import io.github.drizefrize0.vetocore.api.Requests;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Turns a punishment from Discord into a console command (VetoCore /warn and EssentialsX bans by default).
 * Everything is checked first so a Discord user can't sneak extra text into the command.
 * Pure logic, no Minecraft, so it's unit tested.
 */
public final class Punishments {

    public enum Action { WARN, KICK, TEMPBAN, BAN, UNBAN }

    /** Minecraft names: letters, numbers, underscore, 1-16 long. Cracked names follow the same rule here. */
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    /** EssentialsX durations: 30m, 12h, 7d, 2w, 1mo. */
    private static final Pattern DURATION = Pattern.compile("[1-9]\\d{0,3}(s|m|h|d|w|mo)");

    private Punishments() {
    }

    public static Action action(String value) {
        if (value == null) {
            throw new IllegalArgumentException("invalid_action");
        }
        try {
            return Action.valueOf(value.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("invalid_action");
        }
    }

    /**
     * Builds the console command from a template like "tempban %player% %duration% %reason%".
     * Throws IllegalArgumentException with an error code if anything is wrong.
     */
    public static String command(Map<String, String> templates, Action action, String player, String duration,
            String reason, String staff) {
        String template = templates.get(action.name().toLowerCase(java.util.Locale.ROOT));
        if (template == null || template.isBlank()) {
            throw new IllegalArgumentException("action_disabled");
        }
        if (player == null || !NAME.matcher(player).matches()) {
            throw new IllegalArgumentException("invalid_player");
        }
        boolean needsDuration = template.contains("%duration%");
        if (needsDuration && (duration == null || !DURATION.matcher(duration).matches())) {
            throw new IllegalArgumentException("invalid_duration");
        }
        String cleanStaff = Requests.clean(staff, 32).replaceAll("[^A-Za-z0-9_. -]", "");
        String cleanReason = Requests.clean(reason, 180).replace('\\', '/');
        if (cleanReason.isEmpty()) {
            cleanReason = "No reason given";
        }
        if (!cleanStaff.isEmpty()) {
            cleanReason = cleanReason + " (by " + cleanStaff + " via Discord)";
        }
        String command = template
                .replace("%player%", player)
                .replace("%duration%", needsDuration ? duration : "")
                .replace("%reason%", cleanReason)
                .trim();
        return command.startsWith("/") ? command.substring(1) : command;
    }
}
