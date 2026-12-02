package io.github.drizefrize0.vetocore.vote;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One round of the weekly Veto Vote: 2-5 options, one vote per player, and players can change their vote.
 * Pure logic, no Minecraft, so it's unit tested.
 */
public final class VetoVote {

    public static final int MIN_OPTIONS = 2;
    public static final int MAX_OPTIONS = 5;

    private final List<String> options;
    private final Map<UUID, Integer> votes = new LinkedHashMap<>();

    public VetoVote(List<String> options) {
        List<String> cleaned = options.stream().map(String::trim).filter(o -> !o.isEmpty()).toList();
        if (cleaned.size() < MIN_OPTIONS || cleaned.size() > MAX_OPTIONS) {
            throw new IllegalArgumentException("A vote needs " + MIN_OPTIONS + "-" + MAX_OPTIONS + " options");
        }
        if (cleaned.stream().distinct().count() != cleaned.size()) {
            throw new IllegalArgumentException("Options must be different");
        }
        this.options = List.copyOf(cleaned);
    }

    public List<String> options() {
        return options;
    }

    /**
     * Casts or changes a vote. Option numbers start at 1, like players see them.
     * Returns the previous choice (1-based), or 0 if this is their first vote.
     */
    public synchronized int vote(UUID player, int option) {
        if (option < 1 || option > options.size()) {
            throw new IllegalArgumentException("Pick 1-" + options.size());
        }
        Integer previous = votes.put(player, option - 1);
        return previous == null ? 0 : previous + 1;
    }

    /** The player's current choice (1-based), or 0 if they haven't voted. */
    public synchronized int choiceOf(UUID player) {
        Integer choice = votes.get(player);
        return choice == null ? 0 : choice + 1;
    }

    /** Votes per option, in option order. */
    public synchronized List<Integer> tally() {
        List<Integer> counts = new ArrayList<>(Collections.nCopies(options.size(), 0));
        for (int choice : votes.values()) {
            counts.set(choice, counts.get(choice) + 1);
        }
        return counts;
    }

    public synchronized int totalVotes() {
        return votes.size();
    }

    /** The option with the most votes. A tie goes to the option listed first. Returns 1-based. */
    public synchronized int winner() {
        List<Integer> counts = tally();
        int best = 0;
        for (int i = 1; i < counts.size(); i++) {
            if (counts.get(i) > counts.get(best)) {
                best = i;
            }
        }
        return best + 1;
    }

    /** For saving to disk: uuid -> 1-based choice. */
    public synchronized Map<String, Integer> export() {
        Map<String, Integer> out = new LinkedHashMap<>();
        votes.forEach((uuid, choice) -> out.put(uuid.toString(), choice + 1));
        return out;
    }

    /** Rebuilds a vote from disk. Bad entries are skipped. */
    public static VetoVote restore(List<String> options, Map<String, Integer> saved) {
        VetoVote vote = new VetoVote(options);
        saved.forEach((uuid, choice) -> {
            try {
                vote.vote(UUID.fromString(uuid), choice);
            } catch (IllegalArgumentException ignored) {
                // corrupted line in votes.yml; skip it
            }
        });
        return vote;
    }
}
