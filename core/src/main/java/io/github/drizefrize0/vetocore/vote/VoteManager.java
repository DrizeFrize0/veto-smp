package io.github.drizefrize0.vetocore.vote;

import io.github.drizefrize0.vetocore.bot.BotNotifier;
import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

/** Keeps the current Veto Vote and saves it to votes.yml so a restart doesn't lose votes. */
public final class VoteManager {

    private final Plugin plugin;
    private final BotNotifier bot;
    private final File file;
    private VetoVote current;
    private Instant opened;
    private Instant lastAutoOpen;

    public VoteManager(Plugin plugin, BotNotifier bot) {
        this.plugin = plugin;
        this.bot = bot;
        this.file = new File(plugin.getDataFolder(), "votes.yml");
        load();
    }

    public synchronized Optional<VetoVote> current() {
        return Optional.ofNullable(current);
    }

    public synchronized VetoVote start(List<String> options) {
        return start(options, false);
    }

    /** Opens a vote. {@code auto} marks it as the weekly automatic one, so it isn't opened twice. */
    public synchronized VetoVote start(List<String> options, boolean auto) {
        if (current != null) {
            throw new IllegalStateException("A vote is already open. End it with /veto end first.");
        }
        current = new VetoVote(options);
        opened = Instant.now();
        if (auto) {
            lastAutoOpen = opened;
        }
        save();
        bot.send("vote_start", Map.of("options", current.options()));
        return current;
    }

    /** When the open vote started, or null if none is open. */
    public synchronized Instant opened() {
        return current == null ? null : opened;
    }

    public synchronized Instant lastAutoOpen() {
        return lastAutoOpen;
    }

    /** Closes the vote and returns it with the final counts, or empty if none was open. */
    public synchronized Optional<VetoVote> end() {
        VetoVote ended = current;
        current = null;
        opened = null;
        save();
        if (ended != null) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("options", ended.options());
            data.put("tally", ended.tally());
            data.put("winner", ended.options().get(ended.winner() - 1));
            data.put("votes", ended.totalVotes());
            bot.send("vote_end", data);
        }
        return Optional.ofNullable(ended);
    }

    /** Returns the previous choice (0 if first vote). Throws if no vote is open or the option is wrong. */
    public synchronized int vote(UUID player, int option) {
        if (current == null) {
            throw new IllegalStateException("There's no vote open right now.");
        }
        int previous = current.vote(player, option);
        save();
        return previous;
    }

    private void load() {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        long auto = yaml.getLong("last-auto-open", 0);
        lastAutoOpen = auto > 0 ? Instant.ofEpochMilli(auto) : null;
        List<String> options = yaml.getStringList("options");
        if (options.isEmpty()) {
            return;
        }
        Map<String, Integer> saved = new LinkedHashMap<>();
        ConfigurationSection votes = yaml.getConfigurationSection("votes");
        if (votes != null) {
            for (String uuid : votes.getKeys(false)) {
                saved.put(uuid, votes.getInt(uuid));
            }
        }
        try {
            current = VetoVote.restore(options, saved);
            long at = yaml.getLong("opened", 0);
            opened = at > 0 ? Instant.ofEpochMilli(at) : Instant.now(); // older files had no open time
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("votes.yml is broken, ignoring it: " + e.getMessage());
        }
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        if (lastAutoOpen != null) {
            yaml.set("last-auto-open", lastAutoOpen.toEpochMilli());
        }
        if (current != null) {
            yaml.set("opened", opened.toEpochMilli());
            yaml.set("options", current.options());
            current.export().forEach((uuid, choice) -> yaml.set("votes." + uuid, choice));
        }
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not save votes.yml", e);
        }
    }
}
