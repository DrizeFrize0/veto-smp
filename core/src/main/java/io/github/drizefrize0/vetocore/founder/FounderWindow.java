package io.github.drizefrize0.vetocore.founder;

import java.time.Instant;

/** The time when joining earns the Founder tag. Pure logic so it can be tested. */
public record FounderWindow(boolean enabled, Instant until) {

    public boolean isOpen(Instant now) {
        return enabled && until != null && now.isBefore(until);
    }

    /** Fills %player% and %uuid% in the command from config, after checking the name is a real Minecraft name. */
    public static String command(String template, String playerName, String uuid) {
        if (!playerName.matches("[A-Za-z0-9_]{1,16}")) {
            throw new IllegalArgumentException("Not a valid Minecraft name: " + playerName);
        }
        return template.replace("%player%", playerName).replace("%uuid%", uuid);
    }
}
