package io.github.drizefrize0.vetocore.cosmetics;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.drizefrize0.vetocore.cosmetics.CosmeticRules.Def;
import io.github.drizefrize0.vetocore.cosmetics.CosmeticRules.Kind;
import java.nio.file.Files;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CosmeticsTest {

    @Test
    void checksDefinitions() {
        assertNull(CosmeticRules.check(new Def(Kind.TAG, "frosty", "Frosty", 7500, "❄ Frosty", "#BFE9FF")));
        assertNull(CosmeticRules.check(new Def(Kind.COLOUR, "ice", "Ice", 5000, null, "#bfe9ff")));
        assertNull(CosmeticRules.check(new Def(Kind.TRAIL, "snow", "Snow", 1, "SNOWFLAKE", null)));
        assertNotNull(CosmeticRules.check(new Def(Kind.COLOUR, "ice", "Ice", 5000, null, "blue")));
        assertNotNull(CosmeticRules.check(new Def(Kind.TAG, "x", "X", 1, "&k\"; op me", "#FFFFFF"))); // no codes or quotes
        assertNotNull(CosmeticRules.check(new Def(Kind.TAG, "Bad Id", "X", 1, "ok", "#FFFFFF")));
        assertNotNull(CosmeticRules.check(new Def(Kind.HAT, "hat", "Hat", -5, null, null)));
    }

    @Test
    void luckPermsCommands() {
        Def ice = new Def(Kind.COLOUR, "ice", "Ice", 5000, null, "#bfe9ff");
        assertArrayEquals(new String[] {"lp user Nulyx meta removeprefix 200", "lp user Nulyx meta setprefix 200 \"&#BFE9FF\""},
                CosmeticRules.luckPermsCommands("Nulyx", Kind.COLOUR, ice));
        Def tag = new Def(Kind.TAG, "frosty", "Frosty", 7500, "❄ Frosty", "#BFE9FF");
        assertEquals("lp user Nulyx meta setsuffix 200 \" &#BFE9FF❄ Frosty\"", CosmeticRules.luckPermsCommands("Nulyx", Kind.TAG, tag)[1]);
        assertArrayEquals(new String[] {"lp user Nulyx meta removesuffix 200"}, CosmeticRules.luckPermsCommands("Nulyx", Kind.TAG, null));
        assertEquals("$12,000", CosmeticRules.money(12000));
    }

    @Test
    void ownAndSwitch() throws Exception {
        try (CosmeticStore store = new CosmeticStore(Files.createTempDirectory("c").resolve("cosmetics.db"))) {
            UUID p = UUID.randomUUID();
            assertTrue(store.add(p, Kind.TRAIL, "snow", 1));
            assertFalse(store.add(p, Kind.TRAIL, "snow", 2)); // already owned: caller refunds
            assertEquals(Set.of("snow"), store.owned(p, Kind.TRAIL));
            assertEquals(Set.of(), store.owned(p, Kind.TAG));
            store.setActive(p, Kind.TRAIL, "snow");
            store.setActive(p, Kind.TRAIL, "hearts");
            assertEquals("hearts", store.active(p).get(Kind.TRAIL));
            store.setActive(p, Kind.TRAIL, null);
            assertNull(store.active(p).get(Kind.TRAIL));
        }
    }
}
