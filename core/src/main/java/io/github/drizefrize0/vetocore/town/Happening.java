package io.github.drizefrize0.vetocore.town;

import java.util.Map;

/**
 * Something the town did that players should hear about. {@link TownService} turns each one into a chat
 * broadcast, a Discord post (bot event "town_" + type) and, for some, console commands.
 */
public record Happening(Type type, Map<String, Object> data) {

    public enum Type {
        RULE_ANNOUNCED, RULE_LIVE, RULE_VETOED, RULES_EXPIRED,
        NOMINATIONS_OPEN, VOTING_OPEN, CANDIDATE_RUNNING, CANDIDATE_QUALIFIED, RALLY,
        MAYOR_ELECTED, NO_MAYOR, MAYOR_LEFT, MAYOR_ANNOUNCE, MAYOR_TAX, PAY,
        RECALL_STARTED, RECALL_VOTING, RECALL_RESULT,
        SUGGESTION_NEW, SUGGESTION_APPROVED, SUGGESTION_REJECTED;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }
}
