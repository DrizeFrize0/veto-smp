package io.github.drizefrize0.vetocore.guard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GuardTest {

    @TempDir
    Path dir;

    private final Instant t0 = Instant.parse("2027-01-02T15:00:00Z");

    @Test
    void findsAltsOnTheSameIpWithoutStoringTheIp() throws Exception {
        UUID main = UUID.randomUUID();
        UUID alt = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        try (GuardStore store = new GuardStore(dir.resolve("guard.db"), "salt-1")) {
            assertTrue(store.record(main, "Main", "203.0.113.5", t0).isEmpty());
            assertTrue(store.record(stranger, "Stranger", "198.51.100.7", t0).isEmpty());
            List<GuardStore.Account> others = store.record(alt, "Alt", "203.0.113.5", t0.plusSeconds(60));
            assertEquals(1, others.size());
            assertEquals("Main", others.get(0).name());

            // Main later plays from school; the alt link through home stays.
            store.record(main, "MainRenamed", "192.0.2.9", t0.plusSeconds(120));
            assertEquals(List.of("MainRenamed"), store.altsOf(alt).stream().map(GuardStore.Account::name).toList());
            assertEquals(List.of("Alt"), store.altsOf(main).stream().map(GuardStore.Account::name).toList());
            assertTrue(store.altsOf(stranger).isEmpty());
            assertEquals(main, store.findByName("mainrenamed").orElseThrow());
        }
        String raw = java.nio.file.Files.readString(dir.resolve("guard.db"), java.nio.charset.StandardCharsets.ISO_8859_1);
        assertFalse(raw.contains("203.0.113.5"), "raw IPs must never be written");
    }

    @Test
    void hashDependsOnSalt() throws Exception {
        try (GuardStore a = new GuardStore(dir.resolve("a.db"), "one");
             GuardStore b = new GuardStore(dir.resolve("b.db"), "two")) {
            assertEquals(a.hash("1.2.3.4"), a.hash("1.2.3.4"));
            assertNotEquals(a.hash("1.2.3.4"), b.hash("1.2.3.4"));
        }
    }

    @Test
    void forgetsOldLogins() throws Exception {
        try (GuardStore store = new GuardStore(dir.resolve("guard.db"), "s")) {
            store.record(UUID.randomUUID(), "Old", "1.1.1.1", t0);
            store.record(UUID.randomUUID(), "New", "1.1.1.1", t0.plusSeconds(86_400 * 200L));
            assertEquals(1, store.forgetBefore(t0.plusSeconds(86_400)));
        }
    }

    @Test
    void readsProxycheckAnswers() {
        VpnChecker.Verdict vpn = VpnChecker.parse(
                "{\"status\":\"ok\",\"39.137.69.6\":{\"proxy\":\"yes\",\"type\":\"VPN\"}}", "39.137.69.6");
        assertTrue(vpn.known());
        assertTrue(vpn.vpn());
        assertEquals("VPN", vpn.type());

        VpnChecker.Verdict clean = VpnChecker.parse(
                "{\"status\":\"warning\",\"8.8.8.8\":{\"proxy\":\"no\",\"type\":\"Business\"}}", "8.8.8.8");
        assertTrue(clean.known());
        assertFalse(clean.vpn());

        assertFalse(VpnChecker.parse("{\"status\":\"denied\",\"message\":\"limit\"}", "1.2.3.4").known());
        assertFalse(VpnChecker.parse("not json", "1.2.3.4").known());
        assertFalse(VpnChecker.parse("{\"status\":\"ok\"}", "1.2.3.4").known());
    }

    @Test
    void skipsHomeAndTailscaleAddresses() throws Exception {
        assertTrue(VpnChecker.isPrivate(InetAddress.getByName("192.168.1.20")));
        assertTrue(VpnChecker.isPrivate(InetAddress.getByName("127.0.0.1")));
        assertTrue(VpnChecker.isPrivate(InetAddress.getByName("100.124.191.31")));
        assertFalse(VpnChecker.isPrivate(InetAddress.getByName("100.200.1.1")));
        assertFalse(VpnChecker.isPrivate(InetAddress.getByName("8.8.8.8")));
    }
}
