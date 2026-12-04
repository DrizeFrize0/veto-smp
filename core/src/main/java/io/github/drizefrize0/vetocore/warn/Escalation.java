package io.github.drizefrize0.vetocore.warn;

import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * What happens automatically when warnings pile up. Configured as "count -> console command", e.g.
 * 3 -> "essentials:tempban %player% 1d Reached 3 warnings". Only the exact count triggers, so the
 * 4th warning doesn't re-run the 3-warning ban.
 */
public final class Escalation {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    private Escalation() {
    }

    /** The console command to run now, if this warning count has one. */
    public static Optional<String> commandFor(Map<Integer, String> steps, int count, String player) {
        String template = steps.get(count);
        if (template == null || template.isBlank()) {
            return Optional.empty();
        }
        if (!NAME.matcher(player).matches()) {
            throw new IllegalArgumentException("invalid_player");
        }
        String command = template.replace("%player%", player).replace("%count%", Integer.toString(count)).trim();
        return Optional.of(command.startsWith("/") ? command.substring(1) : command);
    }
}
