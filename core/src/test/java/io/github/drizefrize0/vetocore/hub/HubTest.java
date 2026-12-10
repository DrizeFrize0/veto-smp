package io.github.drizefrize0.vetocore.hub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class HubTest {

    @Test
    void notePitches() {
        assertEquals(1.0f, Melody.pitch("F#4"), 1e-4);
        assertEquals(2.0f, Melody.pitch("F#5"), 1e-4);
        assertEquals(0.5f, Melody.pitch("F#3"), 1e-4);
        assertEquals(Melody.pitch("C5"), Melody.pitch("C6"), 1e-4); // out of range moves down an octave
        assertThrows(IllegalArgumentException.class, () -> Melody.pitch("H4"));
    }

    @Test
    void melodyTiming() {
        Melody m = Melody.parse("t", "E4 R:0.5 G4:2 | C4");
        assertEquals(4, m.notes().size());
        assertEquals(1.5, m.notes().get(2).start(), 1e-9);
        assertEquals(0f, m.notes().get(1).pitch());
        assertEquals(4.5, m.beats(), 1e-9);
    }

    @Test
    void allCarolsParseAndStayInRange() {
        assertEquals(4, Carols.ALL.size());
        for (Melody m : Carols.ALL) {
            assertTrue(m.beats() > 10, m.name());
            for (Melody.Note n : m.notes()) {
                assertTrue(n.pitch() == 0 || n.pitch() >= 0.5f && n.pitch() <= 2.0f, m.name());
            }
        }
    }

    @Test
    void huntBookkeeping() {
        List<String> presents = List.of(HuntRules.key("World", 1, 2, 3), HuntRules.key("world", 4, 5, 6));
        Set<String> found = HuntRules.found("world,1,2,3;;world,9,9,9");
        assertEquals(1, HuntRules.progress(found, presents));
        assertEquals("world,1,2,3;world,9,9,9", HuntRules.store(found));
        assertEquals(2, HuntRules.withAdded(presents, "world,1,2,3").size());
        assertEquals(0, HuntRules.found(null).size());
    }

    @Test
    void portals() {
        PortalRules p = PortalRules.parse("wild;world;10;5;3;8;9;-3;tpr");
        assertEquals(8, p.minX());
        assertTrue(p.contains("World", 9, 6, 0));
        assertEquals(false, p.contains("world", 11, 6, 0));
        assertEquals("tpr", p.action());
        PortalRules end = PortalRules.parse("end;world;1;1;1;2;2;2;say:The End opens at the launch event; see you there");
        assertEquals("say:The End opens at the launch event; see you there", end.action());
        List<String> lines = PortalRules.withPortal(List.of(p.line(), end.line()), PortalRules.parse("WILD;world;0;0;0;1;1;1;rtp"));
        assertEquals(2, lines.size());
        assertTrue(lines.get(1).endsWith("rtp"));
        assertEquals(null, PortalRules.parse("bad;world;x;1;1;1;1;1;tpr"));
    }

    @Test
    void portalWaitPrefix() {
        PortalRules plinth = PortalRules.parse("p_wild;world;1;1;1;3;3;3;wait:3 tpr world");
        assertEquals(3, plinth.waitSeconds());
        assertEquals("tpr world", plinth.command());
        PortalRules plain = PortalRules.parse("wild;world;1;1;1;3;3;3;tpr");
        assertEquals(0, plain.waitSeconds());
        assertEquals("tpr", plain.command());
        assertEquals(10, PortalRules.parse("x;world;0;0;0;1;1;1;wait:99 spawn").waitSeconds());
        assertEquals(0, PortalRules.parse("x;world;0;0;0;1;1;1;wait:abc spawn").waitSeconds());
        assertEquals("", PortalRules.parse("x;world;0;0;0;1;1;1;wait:3").command());
    }

    @Test
    void portalParticlesMatchTheirDimension() {
        assertEquals("FLAME", PortalRules.parse("plinth_nether;world;0;0;0;1;1;1;wait:3 tpr world_nether").particle());
        assertEquals("END_ROD", PortalRules.parse("plinth_end;world;0;0;0;1;1;1;say:soon").particle());
        assertEquals("HAPPY_VILLAGER", PortalRules.parse("plinth_wild;world;0;0;0;1;1;1;wait:3 tpr world").particle());
        assertEquals("SNOWFLAKE", PortalRules.parse("sled;world;0;0;0;1;1;1;warp sled").particle());
        assertTrue(PortalRules.parse("plinth_end;world;0;0;0;1;1;1;say:soon").isPlinth());
        assertFalse(PortalRules.parse("end;world;0;0;0;1;1;1;say:soon").isPlinth());
    }
}
