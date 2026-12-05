package io.github.drizefrize0.vetocore.homes;

import java.util.Map;
import java.util.function.Predicate;

/**
 * Paid extra homes (jado's pick, 5 Dec): on top of your rank's homes, each extra one costs double the
 * last. EssentialsX gives the highest home limit you have a permission for, so VetoCore gives one
 * "vh<total>" tier (essentials.sethome.multiple.vh7 = 7 homes). Pure logic, unit tested.
 */
public final class HomeRules {

    public static final String TIER_PREFIX = "vh";
    /** configure.py adds sethome-multiple tiers vh1..vh{MAX_TIER} to EssentialsX's config. */
    public static final int MAX_TIER = 20;

    public record Settings(boolean enabled, long basePrice, int maxExtra, Map<String, Integer> rankHomes) {
    }

    private HomeRules() {
    }

    /** The price of the next home after {@code bought} extra ones: base, then x2 each time. -1 if past the cap. */
    public static long price(int bought, Settings s) {
        if (bought < 0 || bought >= s.maxExtra()) {
            return -1;
        }
        long price = s.basePrice();
        for (int i = 0; i < bought; i++) {
            if (price > Long.MAX_VALUE / 2) {
                return -1;
            }
            price *= 2;
        }
        return price;
    }

    /** Homes from rank alone: the biggest entry the player has (the "default" entry everyone has). */
    public static int rankHomes(Settings s, Predicate<String> hasTier) {
        int best = 0;
        for (Map.Entry<String, Integer> e : s.rankHomes().entrySet()) {
            if (e.getKey().equals("default") || hasTier.test(e.getKey())) {
                best = Math.max(best, e.getValue());
            }
        }
        return best;
    }

    /** The vh tier to give: rank homes + bought, capped. 0 = none (nothing bought). */
    public static int tier(int rankHomes, int bought) {
        return bought <= 0 ? 0 : Math.min(MAX_TIER, rankHomes + bought);
    }
}
