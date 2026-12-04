package io.github.drizefrize0.vetocore.invite;

/** Who may say who invited them. No Bukkit here, so it's tested on its own. */
public final class InviteRules {

    public enum Problem { NONE, TOO_LATE, SELF, UNKNOWN_INVITER, ALREADY_INVITED, SAME_NETWORK, INVITER_FULL }

    public record Check(int playedMinutes, int claimWithinMinutes, boolean self, boolean inviterKnown,
                        boolean alreadyInvited, boolean sameNetwork, int inviterRewarded, int maxPerInviter) {
    }

    private InviteRules() {
    }

    /** The first problem with this /invitedby, in the order the player should hear about it. */
    public static Problem check(Check c) {
        if (c.alreadyInvited()) {
            return Problem.ALREADY_INVITED;
        }
        if (c.playedMinutes() > c.claimWithinMinutes()) {
            return Problem.TOO_LATE;
        }
        if (c.self()) {
            return Problem.SELF;
        }
        if (!c.inviterKnown()) {
            return Problem.UNKNOWN_INVITER;
        }
        if (c.sameNetwork()) {
            return Problem.SAME_NETWORK;
        }
        if (c.maxPerInviter() > 0 && c.inviterRewarded() >= c.maxPerInviter()) {
            return Problem.INVITER_FULL;
        }
        return Problem.NONE;
    }

    /** Minutes played, from Minecraft's play-time statistic (in ticks). */
    public static int minutes(long ticks) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0, ticks) / 20 / 60);
    }
}
