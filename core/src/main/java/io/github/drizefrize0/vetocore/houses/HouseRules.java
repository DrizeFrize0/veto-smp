package io.github.drizefrize0.vetocore.houses;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

/** Prices and dates of house rent. No Minecraft code, so it's unit tested. */
public final class HouseRules {

    public record Settings(boolean enabled, Map<String, Long> prices, Duration period, Duration grace, int maxPerPlayer,
                           int maxPeriodsAhead, int maxTrusted, int mayorPercent, Set<String> blockedBlocks) {

        /** Rent for one period, or -1 when the tier has no price (then the house can't be rented). */
        public long price(HouseSpec house) {
            Long p = prices.get(house.tier());
            return p == null || p < 1 ? -1 : p;
        }
    }

    public enum Status { PAID, OVERDUE, EXPIRED }

    private HouseRules() {
    }

    /** OVERDUE = rent is due and the grace days are running. EXPIRED = grace is over, the house empties. */
    public static Status status(Instant paidUntil, Instant now, Duration grace) {
        if (now.isBefore(paidUntil)) {
            return Status.PAID;
        }
        return now.isBefore(paidUntil.plus(grace)) ? Status.OVERDUE : Status.EXPIRED;
    }

    /**
     * The new paid-until after one payment. It counts from the old date, so paying late doesn't win free days.
     * After a long time offline (server down for weeks) it counts from now, so nobody pays for time they couldn't play.
     */
    public static Instant extend(Instant paidUntil, Instant now, Duration period) {
        Instant next = paidUntil.plus(period);
        return next.isAfter(now) ? next : now.plus(period);
    }

    /** Can they pay one more period now without going further ahead than allowed? */
    public static boolean canPayAhead(Instant paidUntil, Instant now, Settings s) {
        return !extend(paidUntil, now, s.period()).isAfter(now.plus(s.period().multipliedBy(Math.max(1, s.maxPeriodsAhead()))));
    }

    /** The mayor's part of a payment, rounded down. */
    public static long mayorShare(long price, int percent) {
        return price * Math.max(0, Math.min(100, percent)) / 100;
    }

    /** "3 days", "5 hours", "less than an hour". */
    public static String left(Duration d) {
        if (d.toHours() < 1) {
            return "less than an hour";
        }
        long days = d.toDays();
        return days >= 2 ? days + " days" : d.toHours() == 1 ? "1 hour" : d.toHours() + " hours";
    }

    /** "week", "month" or "10 days", for "$1,500 a week". */
    public static String periodName(Duration period) {
        long days = period.toDays();
        return days == 7 ? "week" : days == 30 ? "month" : days == 1 ? "day" : days + " days";
    }

    public static String money(long amount) {
        return "$" + String.format(java.util.Locale.ROOT, "%,d", amount);
    }
}
