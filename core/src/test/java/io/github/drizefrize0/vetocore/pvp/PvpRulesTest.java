package io.github.drizefrize0.vetocore.pvp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PvpRulesTest {

    private final UUID alex = UUID.randomUUID();
    private final UUID sam = UUID.randomUUID();
    private final Instant t0 = Instant.parse("2027-01-02T15:00:00Z");
    private final PvpRules rules = new PvpRules(false, Duration.ofMinutes(5), Duration.ofSeconds(15));

    @Test
    void newPlayersAreSafeAndBothMustOptIn() {
        assertEquals(PvpRules.Verdict.ATTACKER_OFF, rules.check(alex, sam));
        rules.set(alex, true, t0);
        assertEquals(PvpRules.Verdict.VICTIM_OFF, rules.check(alex, sam));
        rules.set(sam, true, t0);
        assertEquals(PvpRules.Verdict.ALLOWED, rules.check(alex, sam));
    }

    @Test
    void turningOnIsInstantButOffHasACooldown() {
        assertEquals(PvpRules.ToggleResult.CHANGED, rules.set(alex, true, t0));
        assertEquals(PvpRules.ToggleResult.COOLDOWN, rules.set(alex, false, t0.plusSeconds(60)));
        assertEquals(240, rules.cooldownSecondsLeft(alex, t0.plusSeconds(60)));
        assertEquals(PvpRules.ToggleResult.CHANGED, rules.set(alex, false, t0.plusSeconds(300)));
        assertEquals(PvpRules.ToggleResult.CHANGED, rules.set(alex, true, t0.plusSeconds(301)), "on again right away");
        assertEquals(PvpRules.ToggleResult.UNCHANGED, rules.set(alex, true, t0.plusSeconds(302)));
    }

    @Test
    void combatTagBlocksTurningOffAndExpires() {
        rules.set(alex, true, t0);
        rules.set(sam, true, t0);
        Instant fight = t0.plusSeconds(600);
        rules.tag(alex, sam, fight);
        assertTrue(rules.isTagged(sam, fight.plusSeconds(14)));
        assertEquals(15, rules.tagSecondsLeft(sam, fight));
        assertEquals(PvpRules.ToggleResult.IN_COMBAT, rules.set(sam, false, fight.plusSeconds(5)));
        assertFalse(rules.isTagged(sam, fight.plusSeconds(15)));
        assertEquals(0, rules.tagSecondsLeft(sam, fight.plusSeconds(20)));
        assertEquals(PvpRules.ToggleResult.CHANGED, rules.set(sam, false, fight.plusSeconds(16)));
    }

    @Test
    void savedSettingWinsOverDefault() {
        rules.load(alex, true);
        assertTrue(rules.isOn(alex));
        rules.unload(alex);
        assertFalse(rules.isOn(alex));
    }

    @Test
    void matchesBlockedCommandsWithNamespacesAndCase() {
        List<String> blocked = List.of("home", "tpa", "spawn");
        assertTrue(PvpRules.isBlockedCommand("/home base", blocked));
        assertTrue(PvpRules.isBlockedCommand("/essentials:HOME", blocked));
        assertTrue(PvpRules.isBlockedCommand("/Spawn", blocked));
        assertFalse(PvpRules.isBlockedCommand("/homes", blocked));
        assertFalse(PvpRules.isBlockedCommand("/msg sam home?", blocked));
    }
}
