package io.github.drizefrize0.vetocore.invite;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/** Who may say who invited them, what inviters earn and who wins the race. No Bukkit here, so it's tested on its own. */
public final class InviteRules {

    public enum Problem { NONE, TOO_LATE, SELF, UNKNOWN_INVITER, ALREADY_INVITED, SAME_NETWORK, INVITER_FULL }

    public record Check(int playedMinutes, int claimWithinMinutes, boolean self, boolean inviterKnown,
                        boolean alreadyInvited, boolean sameNetwork, int inviterRewarded, int maxPerInviter) {
    }

    /** A one-time reward for reaching this many counted invites. {@code reward} is only the text shown to players. */
    public record Milestone(int invites, String reward, List<String> commands) {
    }

    /** One line of the invite leaderboard. */
    public record Standing(UUID uuid, String name, int invites) {
    }

    /** The top-inviter race: invites that finish from start up to (not including) end count. */
    public record Race(Instant start, Instant end, String prize, List<String> exclude, List<String> commands) {

        public boolean running(Instant now) {
            return !now.isBefore(start) && now.isBefore(end);
        }

        public boolean over(Instant now) {
            return !now.isBefore(end);
        }

        /** A new end date is a new race, so next season can have its own winner. */
        public String id() {
            return end.toString();
        }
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

    /** The next milestone after this many invites, if there is one. */
    public static Optional<Milestone> next(int invites, List<Milestone> milestones) {
        return milestones.stream().filter(m -> m.invites() > invites)
                .min(java.util.Comparator.comparingInt(Milestone::invites));
    }

    /** The first player in the standings who may win. Skips excluded names (staff) and anyone banned. */
    public static Optional<Standing> winner(List<Standing> standings, List<String> exclude, Predicate<UUID> banned) {
        List<String> names = exclude.stream().map(n -> n.toLowerCase(Locale.ROOT)).toList();
        return standings.stream()
                .filter(s -> !names.contains(s.name().toLowerCase(Locale.ROOT)) && !banned.test(s.uuid()))
                .findFirst();
    }

    /** Minutes played, from Minecraft's play-time statistic (in ticks). */
    public static int minutes(long ticks) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0, ticks) / 20 / 60);
    }
}
