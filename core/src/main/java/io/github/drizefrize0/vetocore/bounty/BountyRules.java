package io.github.drizefrize0.vetocore.bounty;

/** Plain Java bounty rules. Tested without a server. */
public final class BountyRules {

    public record Settings(boolean enabled, long min, long max, int feePercent) {
    }

    private BountyRules() {
    }

    /** Null if the amount is fine, else the reason to show the player. */
    public static String checkAmount(long amount, Settings s) {
        if (amount < s.min()) {
            return "The smallest bounty is $" + s.min() + ".";
        }
        if (amount > s.max()) {
            return "The biggest bounty is $" + s.max() + ".";
        }
        return null;
    }

    /** What the setter pays: the bounty plus the fee (rounded up). The fee is a money sink. */
    public static long cost(long amount, Settings s) {
        return amount + (amount * Math.max(0, s.feePercent()) + 99) / 100;
    }

    public static long parse(String text) {
        String t = text.replace("$", "").replace(",", "").trim().toLowerCase(java.util.Locale.ROOT);
        long mult = 1;
        if (t.endsWith("k")) {
            mult = 1000;
            t = t.substring(0, t.length() - 1);
        }
        try {
            return Math.multiplyExact(Long.parseLong(t), mult);
        } catch (NumberFormatException | ArithmeticException e) {
            return -1;
        }
    }
}
