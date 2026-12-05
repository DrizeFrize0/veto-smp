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
}
