package io.github.drizefrize0.vetocore.hub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class PetRulesTest {

    @Test
    void readsTheRoster() {
        List<String> problems = new ArrayList<>();
        var pets = PetRules.parse(List.of("Fox:Snow", "snow_golem", "dragon", "polar_bear:baby"), problems);
        assertEquals(1, problems.size());
        assertEquals(new PetRules.Pet("fox", "snow"), pets.get(0));
        assertEquals(new PetRules.Pet("snow_golem", ""), pets.get(1));
        assertEquals(new PetRules.Pet("polar_bear", "baby"), pets.get(2));
        assertEquals(12, PetRules.parse(PetRules.DEFAULT, problems).size());
    }

    @Test
    void capsHowManyPets() {
        List<String> problems = new ArrayList<>();
        assertEquals(PetRules.MAX, PetRules.parse(Collections.nCopies(40, "cat"), problems).size());
        assertEquals(1, problems.size());
    }

    @Test
    void leash() {
        assertEquals(PetRules.Leash.FREE, PetRules.leash(10));
        assertEquals(PetRules.Leash.WALK_BACK, PetRules.leash(50));
        assertEquals(PetRules.Leash.TELEPORT, PetRules.leash(200));
    }

    @Test
    void hubBoxIsCentredOnTheTree() {
        assertTrue(PetRules.inHub(0, 0, PetRules.TREE_DZ));
        assertTrue(PetRules.inHub(90, -120, PetRules.TREE_DZ));     // north-east corner near the mansion
        assertFalse(PetRules.inHub(0, 80, PetRules.TREE_DZ));       // past the south gate
        assertFalse(PetRules.inHub(110, 0, PetRules.TREE_DZ));
    }

    @Test
    void homesRingTheTreeInsideTheLeash() {
        for (int i = 0; i < 12; i++) {
            double[] h = PetRules.home(i, 12, PetRules.TREE_DZ);
            double d = Math.hypot(h[0], h[1] - PetRules.TREE_DZ);
            assertTrue(d >= 15 && d <= PetRules.WANDER, "pet " + i + " at " + d);
        }
    }

    @Test
    void otherHubsMoveThePlaza() {
        int vault = -58;
        assertTrue(PetRules.inHub(0, -150, vault));          // the Capitol, too far north for Mayor's Square
        assertFalse(PetRules.inHub(0, -150, PetRules.TREE_DZ));
        double[] h = PetRules.home(0, 12, vault);
        assertEquals(16, Math.hypot(h[0], h[1] - vault), 0.001);
    }
}
