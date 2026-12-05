package io.github.drizefrize0.vetocore.quests;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * One quest from config.yml, e.g. "Mine 32 coal ore". targets are Bukkit Material or EntityType
 * names (upper case); empty = anything of that type counts.
 */
public record QuestDef(String id, Type type, Set<String> targets, int amount, String name, List<String> rewards) {

    public enum Type { MINE, KILL, FISH, HARVEST, PLAYTIME }

    public boolean matches(Type eventType, String target) {
        return type == eventType && (targets.isEmpty() || targets.contains(target.toUpperCase(Locale.ROOT)));
    }
}
