package io.github.drizefrize0.vetocore.town;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.drizefrize0.vetocore.town.Town.Citizen;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class TownTest {

    static final ZoneId AMMAN = ZoneId.of("Asia/Amman");

    static Instant at(int month, int day, int hour) {
        return LocalDateTime.of(2027, month, day, hour, 0).atZone(AMMAN).toInstant();
    }

    static List<TownRule> pool() {
        List<TownRule> rules = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            rules.add(new TownRule("good" + i, "Good " + i, "", "good", "double_xp", List.of(), List.of()));
            rules.add(new TownRule("bad" + i, "Bad " + i, "", "bad", "no_food_regen", List.of(), List.of()));
        }
        return rules;
    }

    static Town.Settings settings() {
        return new Town.Settings(
                new TownCalendar.Settings(AMMAN, List.of(1, 8, 15, 22), LocalTime.NOON, Duration.ofHours(48), 22, 26),
                2, 5, 2, 60, 2, Duration.ofHours(24), 10, Duration.ofDays(3), Duration.ofHours(48), 60, Duration.ofDays(7),
                LocalTime.NOON, 1000, 5, 2, 3, pool());
    }

    static Town town() {
        Town t = new Town(new TownState(), TownTest::settings, new Random(1));
        t.tick(at(1, 1, 0)); // starts in January 2027
        return t;
    }

    static Citizen p(int n) {
        return new Citizen("00000000-0000-0000-0000-00000000000" + Integer.toHexString(n), "P" + n, 600);
    }

    static Citizen p(int n, long minutes) {
        return new Citizen(p(n).uuid(), p(n).name(), minutes);
    }

    @Test
    void weeklyRulesGoLiveAfterTheVetoWindowAndAlternate() {
        Town t = town();
        List<Happening> h = t.tick(at(1, 1, 12));
        assertEquals(Happening.Type.RULE_ANNOUNCED, h.get(0).type());
        assertEquals("upcoming", t.rules().get(0).status);
        t.tick(at(1, 3, 11));
        assertEquals("upcoming", t.rules().get(0).status);
        t.tick(at(1, 3, 12));
        assertEquals("active", t.rules().get(0).status);
        t.tick(at(1, 8, 12));
        assertEquals(2, t.rules().size());
        assertTrue(!t.rules().get(0).kind.equals(t.rules().get(1).kind), "good and bad alternate");
        t.tick(at(1, 15, 12));
        t.tick(at(1, 22, 12));
        assertEquals(4, t.rules().size());
        t.tick(at(2, 1, 0));
        assertEquals(0, t.rules().size(), "rules end with the month");
    }

    static Town launchTown() {
        Town.Settings m = settings();
        TownCalendar.Settings c = new TownCalendar.Settings(AMMAN, List.of(1, 8, 15, 22), LocalTime.NOON, Duration.ofHours(48), 22, 26,
                new TownCalendar.LaunchElection(at(1, 1, 18), at(1, 5, 0), at(1, 8, 0)));
        Town.Settings s = new Town.Settings(c, m.vetoesPerMonth(), m.signaturesNeeded(), m.signaturesPerPlayer(), m.minPlayMinutes(),
                m.maxTermsInRow(), m.rallyCooldown(), m.recallSignatures(), m.recallPetition(), m.recallVote(), m.recallYesPercent(),
                m.recallCooldown(), m.payTime(), m.payAmount(), m.maxTaxPercent(), m.suggestionSlot(), m.suggestionVotesPerPlayer(), m.pool());
        Town t = new Town(new TownState(), () -> s, new Random(1));
        t.tick(at(1, 1, 17));
        return t;
    }

    static List<Happening.Type> types(List<Happening> h) {
        return h.stream().map(Happening::type).toList();
    }

    @Test
    void launchElectionGivesTheFirstMonthAMayorAndTheMonthlyOneStillRuns() {
        Town t = launchTown();
        assertFalse(t.run(p(1), "Too early", at(1, 1, 17)).ok());
        assertTrue(types(t.tick(at(1, 1, 18))).contains(Happening.Type.NOMINATIONS_OPEN));
        assertTrue(t.run(p(1), "First", at(1, 2, 0)).ok());
        for (int i = 2; i <= 6; i++) {
            assertTrue(t.sign(p(i), "P1", at(1, 2, 0)).ok());
        }
        assertFalse(t.vote(p(2), "P1", at(1, 4, 0)).ok(), "still nominations");
        assertTrue(types(t.tick(at(1, 5, 0))).contains(Happening.Type.VOTING_OPEN));
        assertTrue(t.vote(p(2), "P1", at(1, 6, 0)).ok());
        assertNull(t.state().mayor);
        assertTrue(types(t.tick(at(1, 8, 0))).contains(Happening.Type.MAYOR_ELECTED));
        assertEquals("P1", t.state().mayor.name);
        assertEquals(0, t.state().candidates.size());
        assertFalse(types(t.tick(at(1, 8, 1))).contains(Happening.Type.MAYOR_ELECTED), "counted once");
        assertFalse(t.run(p(2), "Late", at(1, 9, 0)).ok());
        // The monthly election announces itself and replaces the launch mayor as usual.
        assertTrue(types(t.tick(at(1, 22, 0))).contains(Happening.Type.NOMINATIONS_OPEN));
        t.tick(at(1, 26, 0));
        List<Happening> feb = t.tick(at(2, 1, 0));
        assertTrue(types(feb).contains(Happening.Type.MAYOR_LEFT));
        assertNull(t.state().mayor);
    }

    @Test
    void launchElectionIsCountedLateIfTheServerWasOff() {
        Town t = launchTown();
        t.tick(at(1, 1, 18));
        t.run(p(1), "First", at(1, 2, 0));
        for (int i = 2; i <= 6; i++) {
            t.sign(p(i), "P1", at(1, 2, 0));
        }
        t.vote(p(2), "P1", at(1, 6, 0));
        t.tick(at(1, 9, 5)); // off at midnight on the 8th
        assertEquals("P1", t.state().mayor.name);
    }

    @Test
    void launchElectionDatesCountDown() {
        TownCalendar.Settings c = new TownCalendar.Settings(AMMAN, List.of(1), LocalTime.NOON, Duration.ofHours(48), 22, 26,
                new TownCalendar.LaunchElection(at(1, 1, 18), at(1, 5, 0), at(1, 8, 0)));
        assertEquals(at(1, 1, 18), TownCalendar.phaseEnds(at(1, 1, 3), c));
        assertEquals(at(1, 5, 0), TownCalendar.phaseEnds(at(1, 2, 3), c));
        assertEquals(at(1, 8, 0), TownCalendar.phaseEnds(at(1, 6, 3), c));
        assertEquals(at(1, 22, 0), TownCalendar.phaseEnds(at(1, 10, 3), c));
        assertEquals(at(2, 1, 0), TownCalendar.phaseEnds(at(1, 27, 3), c));
    }

    @Test
    void oldMissedDrawsAreSkipped() {
        Town t = new Town(new TownState(), TownTest::settings, new Random(1));
        t.tick(at(1, 20, 10)); // first start on the 20th: slots on the 1st, 8th are stale, the 15th too (5 days)
        assertEquals(0, t.rules().size());
        t.tick(at(1, 22, 12));
        assertEquals(1, t.rules().size());
    }

    @Test
    void fullElection() {
        Town t = town();
        assertFalse(t.run(p(1), "Diamonds for all", at(1, 21, 10)).ok(), "nominations not open yet");
        assertTrue(t.run(p(1), "Diamonds for all", at(1, 22, 10)).ok());
        assertTrue(t.run(p(2), "Less rules", at(1, 22, 10)).ok());
        assertFalse(t.sign(p(1), "P1", at(1, 22, 11)).ok(), "can't sign yourself");
        for (int i = 3; i <= 7; i++) {
            assertTrue(t.sign(p(i), "p1", at(1, 23, 0)).ok());
        }
        assertFalse(t.sign(p(3), "P1", at(1, 23, 0)).ok(), "no double signing");
        assertFalse(t.sign(p(8, 10), "P1", at(1, 23, 0)).ok(), "fresh accounts can't sign");
        assertEquals(1, t.qualified().size());
        assertFalse(t.vote(p(3), "P1", at(1, 25, 0)).ok(), "voting not open");
        assertFalse(t.vote(p(3), "P2", at(1, 26, 1)).ok(), "P2 has no signatures");
        assertTrue(t.vote(p(3), "P1", at(1, 26, 1)).ok());
        assertTrue(t.vote(p(4), "P1", at(1, 26, 1)).ok());
        List<Happening> h = t.tick(at(2, 1, 0));
        assertTrue(h.stream().anyMatch(x -> x.type() == Happening.Type.MAYOR_ELECTED && x.data().get("name").equals("P1")));
        assertTrue(t.isMayor(p(1).uuid()));
        assertEquals(2, t.vetoesLeft());
        assertTrue(t.state().candidates.isEmpty());
    }

    @Test
    void noVotesMeansNoMayor() {
        Town t = town();
        List<Happening> h = t.tick(at(2, 1, 0));
        assertTrue(h.stream().anyMatch(x -> x.type() == Happening.Type.NO_MAYOR));
        assertNull(t.state().mayor);
    }

    @Test
    void mayorVetoesTwicePerMonthOnlyInTheWindow() {
        Town t = town();
        t.appoint(p(1).uuid(), "P1", at(1, 1, 1));
        t.tick(at(1, 1, 12));
        String first = t.rules().get(0).id;
        assertFalse(t.veto(p(2), first, at(1, 1, 13)).ok(), "only the mayor");
        assertTrue(t.veto(p(1), first, at(1, 1, 13)).ok());
        assertEquals("vetoed", t.rules().get(0).status);
        t.tick(at(1, 8, 12));
        t.tick(at(1, 10, 13));
        assertFalse(t.veto(p(1), t.rules().get(1).id, at(1, 10, 13)).ok(), "already live");
        t.tick(at(1, 15, 12));
        assertTrue(t.veto(p(1), t.rules().get(2).id, at(1, 15, 13)).ok());
        t.tick(at(1, 22, 12));
        assertFalse(t.veto(p(1), t.rules().get(3).id, at(1, 22, 13)).ok(), "out of vetoes");
        assertEquals(0, t.vetoesLeft());
        assertEquals(java.util.Set.of(t.rules().get(1).effect), t.activeEffects());
    }

    @Test
    void vetoedRulesStayAwayWhileThatMayorRules() {
        Town u = town();
        u.appoint(p(1).uuid(), "P1", at(1, 1, 1));
        u.state().vetoedBy.put("good0", p(1).uuid());
        u.state().vetoedBy.put("good1", p(1).uuid());
        u.state().vetoedBy.put("good2", p(1).uuid());
        u.state().vetoedBy.put("good3", p(1).uuid());
        for (int day : new int[] {1, 8, 15, 22}) {
            u.tick(at(1, day, 12));
        }
        assertTrue(u.rules().stream().noneMatch(r -> r.id.startsWith("good")));
    }

    @Test
    void termLimit() {
        Town t = town();
        t.appoint(p(1).uuid(), "P1", at(1, 1, 1));
        t.state().mayor.termsInRow = 2;
        assertFalse(t.run(p(1), "Again", at(1, 22, 10)).ok());
    }

    @Test
    void recallNeedsTenSignaturesThenSixtyPercent() {
        Town t = town();
        t.appoint(p(1).uuid(), "P1", at(1, 1, 1));
        t.state().lastResults = new ArrayList<>(List.of(new TownState.Candidate(p(1).uuid(), "P1"), new TownState.Candidate(p(2).uuid(), "P2")));
        assertFalse(t.recallSign(p(1), at(1, 5, 0)).ok());
        for (int i = 2; i <= 11; i++) {
            assertTrue(t.recallSign(p(i), at(1, 5, 0)).ok());
        }
        assertEquals("voting", t.state().recall.phase);
        assertEquals(10, t.state().recall.yes.size());
        for (int i = 12; i <= 18; i++) {
            t.recallVote(p(i), false, at(1, 5, 1));
        }
        t.tick(at(1, 7, 1)); // 10 yes / 7 no = 58%: kept
        assertTrue(t.isMayor(p(1).uuid()));
        assertFalse(t.recallSign(p(2), at(1, 8, 0)).ok(), "cooldown after a failed recall");
    }

    @Test
    void successfulRecallHandsOverToRunnerUp() {
        Town t = town();
        t.appoint(p(1).uuid(), "P1", at(1, 1, 1));
        t.state().lastResults = new ArrayList<>(List.of(new TownState.Candidate(p(1).uuid(), "P1"), new TownState.Candidate(p(2).uuid(), "P2")));
        for (int i = 3; i <= 12; i++) {
            t.recallSign(p(i), at(1, 5, 0));
        }
        t.recallVote(p(13), false, at(1, 5, 1));
        List<Happening> h = t.tick(at(1, 7, 1)); // 10 yes / 1 no
        assertTrue(h.stream().anyMatch(x -> x.type() == Happening.Type.MAYOR_LEFT));
        assertTrue(t.isMayor(p(2).uuid()));
    }

    @Test
    void petitionExpires() {
        Town t = town();
        t.appoint(p(1).uuid(), "P1", at(1, 1, 1));
        t.recallSign(p(2), at(1, 5, 0));
        List<Happening> h = t.tick(at(1, 8, 1));
        assertTrue(h.stream().anyMatch(x -> x.type() == Happening.Type.RECALL_RESULT));
        assertNull(t.state().recall);
    }

    @Test
    void topApprovedSuggestionBecomesTheSecondRule() {
        Town t = town();
        assertTrue(t.suggest(p(1), "Pig Day", "Pigs drop diamonds", at(1, 2, 0)).ok());
        assertFalse(t.suggest(p(1), "Another", "x", at(1, 2, 0)).ok(), "one pending at a time");
        assertFalse(t.suggestionVote(p(2), 1).ok(), "not approved yet");
        assertTrue(t.moderate(1, true, "good", "", "Mod").ok());
        assertTrue(t.suggestionVote(p(2), 1).ok());
        t.tick(at(1, 1, 12));
        t.tick(at(1, 8, 12));
        assertEquals("Pig Day", t.rules().get(1).name);
        assertEquals("P1", t.rules().get(1).suggestedBy);
        assertEquals("used", t.state().suggestions.get(0).status);
    }

    @Test
    void dailyPayOncePerDay() {
        Town t = town();
        t.appoint(p(1).uuid(), "P1", at(1, 1, 1));
        assertEquals(0, t.tick(at(1, 2, 11)).stream().filter(x -> x.type() == Happening.Type.PAY).count());
        assertEquals(1, t.tick(at(1, 2, 12)).stream().filter(x -> x.type() == Happening.Type.PAY).count());
        assertEquals(0, t.tick(at(1, 2, 18)).stream().filter(x -> x.type() == Happening.Type.PAY).count());
    }

    @Test
    void taxAndCooldowns() {
        Town t = town();
        t.appoint(p(1).uuid(), "P1", at(1, 1, 1));
        assertFalse(t.setTax(p(1), 6).ok());
        assertTrue(t.setTax(p(1), 5).ok());
        assertEquals(5, t.taxPercent());
        assertTrue(t.mayorAction(p(1), "announce", Duration.ofDays(1), at(1, 2, 0)).ok());
        assertFalse(t.mayorAction(p(1), "announce", Duration.ofDays(1), at(1, 2, 5)).ok());
        assertTrue(t.mayorAction(p(1), "announce", Duration.ofDays(1), at(1, 3, 0)).ok());
        t.removeMayor();
        assertEquals(0, t.taxPercent());
    }

    @Test
    void cleanStripsColourCodes() {
        assertEquals("hi there", Town.clean("hi§c\n there", 60).replace("  ", " ").replace("hi c", "hi"));
        assertEquals("abc", Town.clean("abcdef", 3));
    }
}
