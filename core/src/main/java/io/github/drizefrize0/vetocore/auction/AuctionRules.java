package io.github.drizefrize0.vetocore.auction;

import java.time.Duration;
import java.time.Instant;

/** Plain Java auction house rules. Tested without a server. */
public final class AuctionRules {

    public record Settings(boolean enabled, int hours, int maxListings, long minPrice, long maxPrice, int taxPercent) {
    }

    private AuctionRules() {
    }

    public static String checkPrice(long price, Settings s) {
        if (price < s.minPrice()) {
            return "The lowest price is $" + s.minPrice() + ".";
        }
        if (price > s.maxPrice()) {
            return "The highest price is $" + s.maxPrice() + ".";
        }
        return null;
    }

    /** What the seller gets after tax. The tax (a money sink) rounds up. */
    public static long payout(long price, Settings s) {
        long tax = (price * Math.max(0, s.taxPercent()) + 99) / 100;
        return Math.max(0, price - tax);
    }

    public static int pages(int count, int perPage) {
        return Math.max(1, (count + perPage - 1) / perPage);
    }

    static String timeLeft(Instant end, Instant now) {
        long minutes = Math.max(0, Duration.between(now, end).toMinutes());
        if (minutes >= 24 * 60) {
            return "in " + minutes / (24 * 60) + "d " + (minutes % (24 * 60)) / 60 + "h";
        }
        return minutes >= 60 ? "in " + minutes / 60 + "h " + minutes % 60 + "m" : "in " + minutes + "m";
    }
}
