package io.github.drizefrize0.vetocore.setup;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SetupTemplateTest {

    @Test
    void fillsSpawnAndNetherCoordinates() {
        assertEquals("worldborder center 812 -340", SetupTemplate.fill("/worldborder center %x% %z%", "world", 812, -340));
        assertEquals("execute in minecraft:the_nether run worldborder center 101 -43",
                SetupTemplate.fill("execute in minecraft:the_nether run worldborder center %nx% %nz%", "world", 812, -340));
        assertEquals("chunky world world", SetupTemplate.fill("chunky world %world%", "world", 0, 0));
    }
}
