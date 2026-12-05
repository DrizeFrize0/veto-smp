package io.github.drizefrize0.vetocore.ranks;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Discord <-> game rank sync, used by the bot API.
 * Discord is the boss for staff ranks: giving someone "Moderator" in Discord runs
 * "lp user NAME parent add mod" here. Only groups in ranks.discord-sync-groups can be set this way,
 * so a stolen bot token can never make anyone owner.
 */
public final class RankSync {

    private final RankStore store;
    private final Supplier<List<String>> allowed;

    public RankSync(RankStore store, Supplier<List<String>> allowed) {
        this.store = store;
        this.allowed = allowed;
    }

    public Set<String> given(UUID uuid) throws Exception {
        return store.given(uuid);
    }

    /** The LuckPerms command, or null if the group isn't allowed or the name isn't a Minecraft name. */
    public String command(String playerName, String group, boolean add) {
        return command(playerName, group, add, allowed.get());
    }

    public static String command(String playerName, String group, boolean add, List<String> allowed) {
        if (playerName == null || !playerName.matches("[A-Za-z0-9_]{1,16}") || group == null) {
            return null;
        }
        String g = group.toLowerCase(Locale.ROOT);
        if (!g.matches("[a-z0-9_-]{1,32}") || allowed.stream().noneMatch(a -> a.equalsIgnoreCase(g))) {
            return null;
        }
        return "lp user " + playerName + " parent " + (add ? "add " : "remove ") + g;
    }
}
