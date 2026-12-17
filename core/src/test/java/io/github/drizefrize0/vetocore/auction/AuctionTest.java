package io.github.drizefrize0.vetocore.auction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuctionTest {

    private final AuctionRules.Settings s = new AuctionRules.Settings(true, 48, 5, 1, 1000000, 5);

    @Test
    void rules() {
        assertEquals(950, AuctionRules.payout(1000, s));
        assertEquals(0, AuctionRules.payout(1, s)); // tiny sales are all tax
        assertNotNull(AuctionRules.checkPrice(0, s));
        assertNull(AuctionRules.checkPrice(10, s));
        assertEquals(1, AuctionRules.pages(0, 45));
        assertEquals(2, AuctionRules.pages(46, 45));
        assertEquals("in 1d 2h", AuctionRules.timeLeft(Instant.EPOCH.plus(Duration.ofHours(26)), Instant.EPOCH));
    }

    @Test
    void onlyOneBuyerWinsAndUnsoldComesBack() throws Exception {
        try (AuctionStore store = new AuctionStore(Files.createTempDirectory("ah").resolve("auction.db"))) {
            UUID seller = UUID.randomUUID();
            Instant now = Instant.parse("2027-01-05T10:00:00Z");
            long a = store.add(seller, "Seller", new byte[] {1}, 100, now, now.plus(Duration.ofHours(48)));
            long b = store.add(seller, "Seller", new byte[] {2}, 200, now, now.plus(Duration.ofHours(1)));
            assertEquals(2, store.countActive(now));
            assertTrue(store.buy(a, UUID.randomUUID(), now));
            assertFalse(store.buy(a, UUID.randomUUID(), now));
            store.unbuy(a);
            assertTrue(store.buy(a, UUID.randomUUID(), now));
            Instant later = now.plus(Duration.ofHours(2));
            assertEquals(1, store.expire(later));
            assertFalse(store.buy(b, UUID.randomUUID(), later));
            assertTrue(store.collect(b, seller));
            assertFalse(store.collect(b, seller));
            assertEquals(0, store.mine(seller).size());
            store.uncollect(b); // seller logged out before the item reached them
            assertEquals(1, store.mine(seller).size());
            assertTrue(store.collect(b, seller));
        }
    }

    @Test
    void sellerCantBuyTheirOwnListing() throws Exception {
        try (AuctionStore store = new AuctionStore(Files.createTempDirectory("ah").resolve("auction.db"))) {
            UUID seller = UUID.randomUUID();
            Instant now = Instant.parse("2027-01-05T10:00:00Z");
            long a = store.add(seller, "Seller", new byte[] {1}, 100, now, now.plus(Duration.ofHours(48)));
            assertFalse(store.buy(a, seller, now));
            assertTrue(store.buy(a, UUID.randomUUID(), now));
        }
    }
}
