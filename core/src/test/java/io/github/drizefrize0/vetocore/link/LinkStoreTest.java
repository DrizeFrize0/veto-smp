package io.github.drizefrize0.vetocore.link;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LinkStoreTest {

    @TempDir
    Path dir;

    private LinkStore store;
    private final UUID steve = UUID.randomUUID();
    private final UUID alex = UUID.randomUUID();

    @BeforeEach
    void open() throws Exception {
        store = new LinkStore(dir.resolve("links.db"));
    }

    @AfterEach
    void close() throws Exception {
        store.close();
    }

    @Test
    void savedLinkCanBeFoundBothWays() throws Exception {
        assertEquals(LinkStore.SaveResult.SAVED, store.save(new LinkStore.Link(steve, "Steve", "111111111111111111", 1L)));
        assertEquals("Steve", store.findByDiscord("111111111111111111").orElseThrow().name());
        assertEquals("111111111111111111", store.findByUuid(steve).orElseThrow().discordId());
    }

    @Test
    void discordAccountCannotLinkTwoMinecraftAccounts() throws Exception {
        store.save(new LinkStore.Link(steve, "Steve", "111111111111111111", 1L));
        assertEquals(LinkStore.SaveResult.DISCORD_TAKEN,
                store.save(new LinkStore.Link(alex, "Alex", "111111111111111111", 2L)));
        assertTrue(store.findByUuid(alex).isEmpty());
    }

    @Test
    void relinkingSameMinecraftAccountReplacesDiscord() throws Exception {
        store.save(new LinkStore.Link(steve, "Steve", "111111111111111111", 1L));
        store.save(new LinkStore.Link(steve, "Steve", "222222222222222222", 2L));
        assertTrue(store.findByDiscord("111111111111111111").isEmpty());
        assertEquals(steve, store.findByDiscord("222222222222222222").orElseThrow().uuid());
    }

    @Test
    void deleteRemovesAndReturnsTheLink() throws Exception {
        store.save(new LinkStore.Link(steve, "Steve", "111111111111111111", 1L));
        assertEquals(steve, store.deleteByDiscord("111111111111111111").orElseThrow().uuid());
        assertTrue(store.findByUuid(steve).isEmpty());
        assertTrue(store.deleteByUuid(steve).isEmpty());
    }

    @Test
    void linksSurviveReopening() throws Exception {
        store.save(new LinkStore.Link(steve, "Steve", "111111111111111111", 1L));
        store.close();
        store = new LinkStore(dir.resolve("links.db"));
        assertTrue(store.findByUuid(steve).isPresent());
    }

    @Test
    void linkRewardOnlyOncePerMinecraftAndDiscordAccount() throws Exception {
        UUID steve = UUID.randomUUID();
        UUID alt = UUID.randomUUID();
        assertTrue(store.claimReward(steve, "111111111111111111"));
        assertFalse(store.claimReward(steve, "111111111111111111")); // relink
        assertFalse(store.claimReward(steve, "222222222222222222")); // same player, new Discord
        assertFalse(store.claimReward(alt, "111111111111111111"));   // same Discord, alt account
        assertTrue(store.claimReward(alt, "333333333333333333"));
    }
}
