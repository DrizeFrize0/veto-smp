package io.github.drizefrize0.vetocore.town;

import java.util.List;

/**
 * A rule in the pool (config.yml town.rules). {@code effect} is a built-in effect from {@link RuleEffects},
 * or blank for a rule that only runs commands or is enforced by staff.
 */
public record TownRule(String id, String name, String description, String kind, String effect,
                       List<String> startCommands, List<String> endCommands) {

    public static final String GOOD = "good";
    public static final String BAD = "bad";

    public TownRule {
        kind = BAD.equalsIgnoreCase(kind) ? BAD : GOOD;
        effect = effect == null ? "" : effect;
        startCommands = startCommands == null ? List.of() : List.copyOf(startCommands);
        endCommands = endCommands == null ? List.of() : List.copyOf(endCommands);
    }
}
