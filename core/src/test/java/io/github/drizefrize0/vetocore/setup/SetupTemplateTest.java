package io.github.drizefrize0.vetocore.setup;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;

class SetupTemplateTest {

    @Test
    void fillsHubOffsets() {
        assertEquals("npc create guide_wild --position 38 95 929 --world world",
                SetupTemplate.fillHub("/npc create guide_wild --position %x-6% %y+1% %z+13% --world %world%",
                        "world", 44, 94, 916));
        assertEquals("npc create a --position 47.5 94 -12.5",
                SetupTemplate.fillHub("npc create a --position %x+3.5% %y% %z-928.5%", "world", 44, 94, 916));
        assertEquals("dh h create top -l:world:44:100:916",
                SetupTemplate.fillHub("dh h create top -l:%world%:%x%:%y+6%:%z%", "world", 44, 94, 916));
    }

    @Test
    void skipsCommentsAndBlanks() {
        assertEquals(List.of("a", "b"), SetupTemplate.lines(List.of("# hi", "", " a ", "b")));
    }

    @Test
    void worldTemplateStillWorks() {
        assertEquals("worldborder center 44 916", SetupTemplate.fill("worldborder center %x% %z%", "world", 44, 916));
    }

    @Test
    void readsTheTeleportBeforeAWarp() {
        assertArrayEquals(new double[] {44.5, -18, 856.5, 0, 0},
                SetupTemplate.teleport(SetupTemplate.fillHub("/tp @s %x+0.5% %y+2% %z-62.5% 0 0", "world", 44, -20, 919)));
        assertNull(SetupTemplate.teleport("setwarp afk"));
        assertEquals("afk", SetupTemplate.warpName("/setwarp afk"));
        assertNull(SetupTemplate.warpName("/setspawn"));
        assertNull(SetupTemplate.teleport("tp @s ~ ~ ~ 0 0"));
    }
}
