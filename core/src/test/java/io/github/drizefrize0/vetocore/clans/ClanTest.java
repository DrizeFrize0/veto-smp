package io.github.drizefrize0.vetocore.clans;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ClanTest {

    private static final ClanRules.Settings S = new ClanRules.Settings(2500, 3, 5, false);

    @Test
    void tagsAndNames() {
        assertNull(ClanRules.checkTag("VETO"));
        assertNull(ClanRules.checkTag("ab"));
        assertNotNull(ClanRules.checkTag("a"));
        assertNotNull(ClanRules.checkTag("TOOLONG"));
        assertNotNull(ClanRules.checkTag("v-t"));
        assertNull(ClanRules.checkName("The Snow Owls"));
        assertNotNull(ClanRules.checkName("ab"));
        assertNotNull(ClanRules.checkName(" padded "));
        assertNotNull(ClanRules.checkName("<red>evil"));
        assertEquals("VETO", ClanRules.key("veto"));
    }

    @Test
    void limits() {
        assertFalse(ClanRules.full(2, S));
        assertTrue(ClanRules.full(3, S));
        assertTrue(ClanRules.inviteValid(0, 5 * 60_000L, S));
        assertFalse(ClanRules.inviteValid(0, 5 * 60_000L + 1, S));
    }

    @Test
    void storeKeepsOneClanPerPlayerAndCascades(@TempDir Path dir) throws Exception {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        try (ClanStore store = new ClanStore(dir.resolve("clans.db"))) {
            assertTrue(store.create("OWL", "Snow Owls", a, "Ann", 1L));
            assertFalse(store.create("OWL", "Other", b, "Bob", 2L), "tag taken");
            assertFalse(store.create("FOX", "snow owls", b, "Bob", 2L), "name taken, any case");
            assertTrue(store.create("FOX", "Fire Foxes", b, "Bob", 2L));
            assertFalse(store.join("OWL", b, "Bob"), "already in FOX");
            assertEquals("FOX", store.memberships().get(b));
            store.disband("FOX");
            assertNull(store.memberships().get(b), "members go with the clan");
            assertTrue(store.join("OWL", b, "Bob"));
            assertEquals(2, store.members("OWL").size());
            store.setLeader("OWL", b);
            assertEquals(b, store.clan("OWL").leader());
            store.setHome("OWL", "world,1,2,3,0,0");
            assertEquals("world,1,2,3,0,0", store.clan("OWL").home());
            store.leave(a);
            assertEquals(1, store.members("OWL").size());
        }
    }
}
