package io.github.drizefrize0.vetocore.ranks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PlaytimeRanksTest {

    private final PlaytimeRanks ranks = new PlaytimeRanks(List.of(
            new PlaytimeRanks.Rank("explorer", "Explorer", 24, List.of()),
            new PlaytimeRanks.Rank("settler", "Settler", 5, List.of())));

    @Test
    void givesEachReachedRankOnceInOrder() {
        assertEquals(List.of(), ranks.due(299, Set.of()));
        assertEquals("settler", ranks.due(300, Set.of()).get(0).id());
        // someone who played 30h before ranks existed gets both, lowest first
        assertEquals(List.of("settler", "explorer"), ranks.due(30 * 60, Set.of()).stream().map(PlaytimeRanks.Rank::id).toList());
        assertEquals(List.of("explorer"), ranks.due(30 * 60, Set.of("settler")).stream().map(PlaytimeRanks.Rank::id).toList());
    }

    @Test
    void currentAndNext() {
        assertNull(ranks.current(10));
        assertEquals("settler", ranks.next(10).id());
        assertEquals("settler", ranks.current(6 * 60).id());
        assertEquals("explorer", ranks.next(6 * 60).id());
        assertNull(ranks.next(100 * 60));
    }

    @Test
    void progressBar() {
        assertEquals("□□□□□□□□□□", PlaytimeRanks.bar(0, 0, 5));
        assertEquals("■■■■■□□□□□", PlaytimeRanks.bar(150, 0, 5));
        assertEquals("■■■■■■■■■■", PlaytimeRanks.bar(999, 0, 5));
        assertEquals("2h 5m", PlaytimeRanks.hoursText(125));
    }

    @Test
    void storeRemembersGivenRanks() throws Exception {
        Path dir = Files.createTempDirectory("ranks");
        try (RankStore store = new RankStore(dir.resolve("ranks.db"))) {
            UUID id = UUID.randomUUID();
            assertTrue(store.give(id, "settler", Instant.now()));
            assertFalse(store.give(id, "settler", Instant.now()));
            assertEquals(Set.of("settler"), store.given(id));
        }
    }

    @Test
    void discordSyncOnlyAllowedGroups() {
        List<String> allowed = List.of("mod", "helper");
        assertEquals("lp user Nulyx parent add mod", RankSync.command("Nulyx", "Mod", true, allowed));
        assertEquals("lp user Nulyx parent remove helper", RankSync.command("Nulyx", "helper", false, allowed));
        assertNull(RankSync.command("Nulyx", "owner", true, allowed));
        assertNull(RankSync.command("bad name; op", "mod", true, allowed));
        assertNull(RankSync.command(null, "mod", true, allowed));
    }
}
