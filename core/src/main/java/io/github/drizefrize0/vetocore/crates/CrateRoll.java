package io.github.drizefrize0.vetocore.crates;

import java.util.List;
import java.util.random.RandomGenerator;

/** Weighted random pick. Plain Java so the odds can be tested. */
public final class CrateRoll {

    public record Reward(String name, int weight, List<String> commands) {
    }

    public record Crate(String id, String name, String icon, List<Reward> rewards) {
        public int totalWeight() {
            return rewards.stream().mapToInt(r -> Math.max(0, r.weight())).sum();
        }

        /** "12.5%" style chance for the preview. */
        public String chance(Reward r) {
            int total = totalWeight();
            return total == 0 ? "0%" : String.format(java.util.Locale.ROOT, "%.1f%%", 100.0 * Math.max(0, r.weight()) / total);
        }
    }

    private CrateRoll() {
    }

    public static Reward pick(List<Reward> rewards, RandomGenerator random) {
        int total = rewards.stream().mapToInt(r -> Math.max(0, r.weight())).sum();
        if (total <= 0) {
            return null;
        }
        int roll = random.nextInt(total);
        for (Reward r : rewards) {
            roll -= Math.max(0, r.weight());
            if (roll < 0) {
                return r;
            }
        }
        return rewards.get(rewards.size() - 1);
    }
}
