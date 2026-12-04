package io.github.drizefrize0.vetocore.servervote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerVoteTest {

    private static final ZoneId AMMAN = ZoneId.of("Asia/Amman");

    @TempDir
    Path dir;

    @Test
    void repeatVotesInsideTheCooldownAreIgnored() {
        Instant last = Instant.parse("2027-01-05T10:00:00Z");
        Duration cooldown = Duration.ofHours(20);
        assertFalse(VoteRules.isRepeat(null, last, cooldown));
        assertTrue(VoteRules.isRepeat(last, last.plus(Duration.ofHours(19)), cooldown));
        assertFalse(VoteRules.isRepeat(last, last.plus(Duration.ofHours(20)), cooldown));
    }

    @Test
    void monthsFollowAmmanTimeNotUtc() {
        // 31 Jan 22:30 UTC is already 1 Feb in Amman (UTC+3).
        assertEquals(YearMonth.of(2027, 2), VoteRules.month(Instant.parse("2027-01-31T22:30:00Z"), AMMAN));
        assertEquals(Instant.parse("2027-01-31T21:00:00Z"), VoteRules.start(YearMonth.of(2027, 2), AMMAN));
    }

    @Test
    void serviceNamesAreCleanedAndCommandsFilled() {
        assertEquals("minecraft-mp.com", VoteRules.cleanService("minecraft-mp.com"));
        assertEquals("evil say hi", VoteRules.cleanService("evil; say hi\n"));
        assertEquals("a server list", VoteRules.cleanService("§§"));
        assertEquals("a server list", VoteRules.cleanService(null));
        assertEquals("essentials:eco give Steve 250", VoteRules.command("essentials:eco give %player% 250", "Steve", "x"));
        assertThrows(IllegalArgumentException.class, () -> VoteRules.command("eco give %player% 1", "Steve; op me", "x"));
    }

    @Test
    void offlineVotesArePaidOnceOnJoin() throws Exception {
        try (ServerVoteStore store = new ServerVoteStore(dir.resolve("votes.db"))) {
            UUID steve = UUID.randomUUID();
            Instant t = Instant.parse("2027-01-05T10:00:00Z");
            store.add(steve, "Steve", "siteA", t, false);
            store.add(steve, "Steve", "siteB", t.plusSeconds(60), false);
            store.add(steve, "Steve", "siteC", t.plusSeconds(120), true);
            assertEquals(List.of("siteA", "siteB"), store.takePending(steve));
            assertEquals(List.of(), store.takePending(steve));
            assertEquals(t.plusSeconds(60), store.last(steve, "siteB"));
            assertNull(store.last(steve, "siteD"));
        }
    }

    @Test
    void topVotersCountsOnlyThatMonth() throws Exception {
        try (ServerVoteStore store = new ServerVoteStore(dir.resolve("votes.db"))) {
            UUID a = UUID.randomUUID();
            UUID b = UUID.randomUUID();
            YearMonth jan = YearMonth.of(2027, 1);
            Instant from = VoteRules.start(jan, AMMAN);
            Instant to = VoteRules.start(jan.plusMonths(1), AMMAN);
            store.add(a, "Alex", "s1", from.plusSeconds(10), true);
            store.add(b, "Bee", "s1", from.plusSeconds(20), true);
            store.add(b, "Bee", "s2", from.plusSeconds(30), true);
            store.add(a, "Alex", "s1", from.minusSeconds(10), true); // December, doesn't count
            store.add(a, "AlexNew", "s2", to.minusSeconds(10), true); // renamed, latest name shows
            List<ServerVoteStore.Count> top = store.top(from, to, 10);
            assertEquals(2, top.size());
            // Tie on 2 votes: Bee got there first.
            assertEquals(new ServerVoteStore.Count("Bee", 2), top.get(0));
            assertEquals(new ServerVoteStore.Count("AlexNew", 2), top.get(1));
            assertEquals(2, store.count(a, from, to));
        }
    }

    @Test
    void metaIsSaved() throws Exception {
        try (ServerVoteStore store = new ServerVoteStore(dir.resolve("votes.db"))) {
            assertNull(store.meta("announced"));
            store.setMeta("announced", "2027-01");
            store.setMeta("announced", "2027-02");
            assertEquals("2027-02", store.meta("announced"));
        }
    }

    @Test
    void rewardTextMatchesTheCommands() {
        assertEquals("money and claim blocks", VoteRules.rewardText(
                List.of("essentials:eco give %player% 250", "griefprevention:adjustbonusclaimblocks %player% 100")));
        assertEquals("money", VoteRules.rewardText(List.of("essentials:eco give %player% 250")));
        assertEquals("a reward", VoteRules.rewardText(List.of()));
    }
}
