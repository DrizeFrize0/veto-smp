package io.github.drizefrize0.vetocore.invite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class InviteTest {

    @TempDir
    Path dir;

    private static InviteRules.Check ok() {
        return new InviteRules.Check(10, 60, false, true, false, false, 0, 10);
    }

    @Test
    void rulesInTheRightOrder() {
        assertEquals(InviteRules.Problem.NONE, InviteRules.check(ok()));
        assertEquals(InviteRules.Problem.TOO_LATE, InviteRules.check(new InviteRules.Check(61, 60, false, true, false, false, 0, 10)));
        assertEquals(InviteRules.Problem.SELF, InviteRules.check(new InviteRules.Check(10, 60, true, true, false, false, 0, 10)));
        assertEquals(InviteRules.Problem.UNKNOWN_INVITER, InviteRules.check(new InviteRules.Check(10, 60, false, false, false, false, 0, 10)));
        assertEquals(InviteRules.Problem.ALREADY_INVITED, InviteRules.check(new InviteRules.Check(99, 60, true, false, true, true, 99, 10)));
        assertEquals(InviteRules.Problem.SAME_NETWORK, InviteRules.check(new InviteRules.Check(10, 60, false, true, false, true, 0, 10)));
        assertEquals(InviteRules.Problem.INVITER_FULL, InviteRules.check(new InviteRules.Check(10, 60, false, true, false, false, 10, 10)));
        assertEquals(InviteRules.Problem.NONE, InviteRules.check(new InviteRules.Check(10, 60, false, true, false, false, 50, 0)));
    }

    @Test
    void playTimeTicksToMinutes() {
        assertEquals(0, InviteRules.minutes(-5));
        assertEquals(2, InviteRules.minutes(20 * 60 * 2 + 19));
        assertEquals(120, InviteRules.minutes(20L * 60 * 120));
    }

    @Test
    void eachInvitePaysOnceForBothSides() throws Exception {
        try (InviteStore store = new InviteStore(dir.resolve("invites.db"))) {
            UUID alex = UUID.randomUUID();
            UUID bee = UUID.randomUUID();
            UUID cat = UUID.randomUUID();
            Instant t = Instant.parse("2027-01-03T10:00:00Z");
            assertTrue(store.add(bee, "Bee", alex, "Alex", t));
            assertFalse(store.add(bee, "Bee", cat, "Cat", t)); // only one inviter per player
            assertTrue(store.add(cat, "Cat", alex, "Alex", t));

            assertEquals(List.of(), store.takeInviterRewards(alex)); // nobody has played 2 hours yet
            assertTrue(store.markRewarded(bee, t.plusSeconds(7200)));
            assertFalse(store.markRewarded(bee, t.plusSeconds(7500)));
            assertNotNull(store.of(bee).orElseThrow().rewardedAt());

            assertEquals(1, store.rewardedCount(alex));
            assertEquals(List.of("Bee"), store.takeInviterRewards(alex));
            assertEquals(List.of(), store.takeInviterRewards(alex));
            assertEquals(2, store.invitedBy(alex).size());
        }
    }

    private static final List<InviteRules.Milestone> MILESTONES = List.of(
            new InviteRules.Milestone(1, "$100", List.of()), new InviteRules.Milestone(3, "$200", List.of()),
            new InviteRules.Milestone(5, "$350", List.of()));

    private static final Instant START = Instant.parse("2027-01-01T15:00:00Z");
    private static final Instant END = Instant.parse("2027-01-15T15:00:00Z");

    private static UUID friend(InviteStore store, UUID inviter, String inviterName, Instant counted) throws Exception {
        UUID uuid = UUID.randomUUID();
        store.add(uuid, "F" + uuid.toString().substring(0, 8), inviter, inviterName, counted.minusSeconds(7200));
        assertTrue(store.markRewarded(uuid, counted));
        return uuid;
    }

    private static List<String> take(InviteStore store, UUID inviter) throws Exception {
        return store.takeMilestones(inviter, MILESTONES).stream().map(InviteRules.Milestone::reward).toList();
    }

    @Test
    void milestonesPayOnceAt1And3And5() throws Exception {
        try (InviteStore store = new InviteStore(dir.resolve("invites.db"))) {
            UUID alex = UUID.randomUUID();
            assertEquals(List.of(), take(store, alex));
            friend(store, alex, "Alex", START);
            assertEquals(List.of("$100"), take(store, alex));
            assertEquals(List.of(), take(store, alex));
            friend(store, alex, "Alex", START);
            assertEquals(List.of(), take(store, alex));
            // Three friends finish while Alex is offline: both missed milestones pay together.
            friend(store, alex, "Alex", START);
            friend(store, alex, "Alex", START);
            friend(store, alex, "Alex", START);
            assertEquals(List.of("$200", "$350"), take(store, alex));
            friend(store, alex, "Alex", START);
            assertEquals(List.of(), take(store, alex));
        }
    }

    @Test
    void nextMilestone() {
        assertEquals(1, InviteRules.next(0, MILESTONES).orElseThrow().invites());
        assertEquals(3, InviteRules.next(1, MILESTONES).orElseThrow().invites());
        assertEquals(5, InviteRules.next(4, MILESTONES).orElseThrow().invites());
        assertTrue(InviteRules.next(5, MILESTONES).isEmpty());
    }

    @Test
    void blockedInvitesNeverCount() throws Exception {
        try (InviteStore store = new InviteStore(dir.resolve("invites.db"))) {
            UUID alex = UUID.randomUUID();
            UUID alt = UUID.randomUUID();
            store.add(alt, "Alt", alex, "Alex", START);
            store.block(alt);
            assertTrue(store.of(alt).orElseThrow().blocked());
            assertFalse(store.markRewarded(alt, START.plusSeconds(7200)));
            assertEquals(0, store.rewardedCount(alex));
            assertEquals(List.of(), store.standings(START, END, 10));
        }
    }

    @Test
    void raceCountsOnlyItsWindowAndTiesGoToWhoWasFirst() throws Exception {
        try (InviteStore store = new InviteStore(dir.resolve("invites.db"))) {
            UUID alex = UUID.randomUUID();
            UUID bee = UUID.randomUUID();
            UUID cat = UUID.randomUUID();
            friend(store, bee, "Bee", START.plusSeconds(50));
            friend(store, bee, "Bee", START.plusSeconds(200));
            friend(store, alex, "Alex", START);
            friend(store, alex, "Alex", START.plusSeconds(100));
            friend(store, alex, "Alex", END); // one second too late
            friend(store, cat, "Cat", START.minusSeconds(1)); // before launch
            List<InviteRules.Standing> top = store.standings(START, END, 10);
            assertEquals(List.of(new InviteRules.Standing(alex, "Alex", 2), new InviteRules.Standing(bee, "Bee", 2)), top);
        }
    }

    @Test
    void winnerSkipsExcludedAndBanned() {
        InviteRules.Standing owner = new InviteRules.Standing(UUID.randomUUID(), "Nulyx", 9);
        InviteRules.Standing cheater = new InviteRules.Standing(UUID.randomUUID(), "Cheater", 8);
        InviteRules.Standing alex = new InviteRules.Standing(UUID.randomUUID(), "Alex", 7);
        List<InviteRules.Standing> all = List.of(owner, cheater, alex);
        assertEquals(alex, InviteRules.winner(all, List.of("nulyx"), cheater.uuid()::equals).orElseThrow());
        assertTrue(InviteRules.winner(List.of(owner), List.of("nulyx"), u -> false).isEmpty());
        assertTrue(InviteRules.winner(List.of(), List.of(), u -> false).isEmpty());
    }

    @Test
    void eachRaceHasOneWinner() throws Exception {
        InviteRules.Race race = new InviteRules.Race(START, END, "prize", List.of(), List.of());
        assertFalse(race.running(START.minusSeconds(1)));
        assertTrue(race.running(START));
        assertFalse(race.running(END));
        assertTrue(race.over(END));
        InviteRules.Standing alex = new InviteRules.Standing(UUID.randomUUID(), "Alex", 7);
        InviteRules.Standing bee = new InviteRules.Standing(UUID.randomUUID(), "Bee", 8);
        try (InviteStore store = new InviteStore(dir.resolve("invites.db"))) {
            assertTrue(store.recordWinner(race.id(), alex, END));
            assertFalse(store.recordWinner(race.id(), bee, END));
        }
        // Still there after a restart (which also runs the table upgrade a second time).
        try (InviteStore store = new InviteStore(dir.resolve("invites.db"))) {
            assertEquals(alex, store.winnerOf(race.id()).orElseThrow());
        }
    }

    @Test
    void opensADatabaseFromBeforeMilestones() throws Exception {
        Path file = dir.resolve("old.db");
        UUID bee = UUID.randomUUID();
        try (java.sql.Connection c = java.sql.DriverManager.getConnection("jdbc:sqlite:" + file);
             java.sql.Statement s = c.createStatement()) {
            s.executeUpdate("CREATE TABLE invites (invitee TEXT PRIMARY KEY, invitee_name TEXT NOT NULL, inviter TEXT NOT NULL,"
                    + " inviter_name TEXT NOT NULL, created_at INTEGER NOT NULL, rewarded_at INTEGER, inviter_paid INTEGER NOT NULL DEFAULT 0)");
            s.executeUpdate("INSERT INTO invites VALUES ('" + bee + "', 'Bee', '" + UUID.randomUUID() + "', 'Alex', 1, NULL, 0)");
        }
        try (InviteStore store = new InviteStore(file)) {
            assertFalse(store.of(bee).orElseThrow().blocked());
            assertTrue(store.markRewarded(bee, START));
        }
    }
}
