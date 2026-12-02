package io.github.drizefrize0.vetocore.vote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VetoVoteTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();

    private VetoVote vote() {
        return new VetoVote(List.of("Double ore", "No phantoms", "Keep inventory"));
    }

    @Test
    void countsVotesAndPicksWinner() {
        VetoVote v = vote();
        v.vote(a, 2);
        v.vote(b, 2);
        v.vote(c, 3);
        assertEquals(List.of(0, 2, 1), v.tally());
        assertEquals(2, v.winner());
        assertEquals(3, v.totalVotes());
    }

    @Test
    void playerCanChangeVoteButOnlyCountsOnce() {
        VetoVote v = vote();
        assertEquals(0, v.vote(a, 1));
        assertEquals(1, v.vote(a, 3));
        assertEquals(List.of(0, 0, 1), v.tally());
        assertEquals(3, v.choiceOf(a));
    }

    @Test
    void tieGoesToFirstOption() {
        VetoVote v = vote();
        v.vote(a, 3);
        v.vote(b, 2);
        assertEquals(2, v.winner());
        assertEquals(1, vote().winner(), "no votes = first option");
    }

    @Test
    void rejectsBadOptionsAndChoices() {
        assertThrows(IllegalArgumentException.class, () -> new VetoVote(List.of("Only one")));
        assertThrows(IllegalArgumentException.class, () -> new VetoVote(List.of("Same", "Same")));
        assertThrows(IllegalArgumentException.class, () -> new VetoVote(List.of("1", "2", "3", "4", "5", "6")));
        VetoVote v = vote();
        assertThrows(IllegalArgumentException.class, () -> v.vote(a, 0));
        assertThrows(IllegalArgumentException.class, () -> v.vote(a, 4));
    }

    @Test
    void survivesSaveAndRestore() {
        VetoVote v = vote();
        v.vote(a, 2);
        v.vote(b, 3);
        Map<String, Integer> saved = new java.util.HashMap<>(v.export());
        saved.put("not-a-uuid", 1);
        saved.put(UUID.randomUUID().toString(), 9);
        VetoVote restored = VetoVote.restore(v.options(), saved);
        assertEquals(v.tally(), restored.tally());
        assertEquals(2, restored.choiceOf(a));
    }
}
