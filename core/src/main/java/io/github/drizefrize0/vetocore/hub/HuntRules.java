package io.github.drizefrize0.vetocore.hub;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The present hunt's bookkeeping: where the presents are, and which ones a player found. Unit tested. */
public final class HuntRules {

    private HuntRules() {
    }

    /** "world,12,70,-30" for a block. */
    public static String key(String world, int x, int y, int z) {
        return world.toLowerCase(Locale.ROOT) + "," + x + "," + y + "," + z;
    }

    /** The found set is kept on the player as "key;key;key". */
    public static Set<String> found(String stored) {
        Set<String> out = new LinkedHashSet<>();
        if (stored != null) {
            for (String k : stored.split(";")) {
                if (!k.isBlank()) {
                    out.add(k);
                }
            }
        }
        return out;
    }

    public static String store(Set<String> found) {
        return String.join(";", found);
    }

    /** Counts only presents that are still in the hunt (a moved present doesn't count twice). */
    public static int progress(Set<String> found, List<String> presents) {
        int n = 0;
        for (String p : presents) {
            if (found.contains(p)) {
                n++;
            }
        }
        return n;
    }

    public static List<String> withAdded(List<String> presents, String key) {
        List<String> out = new ArrayList<>(presents);
        if (!out.contains(key)) {
            out.add(key);
        }
        return out;
    }
}
