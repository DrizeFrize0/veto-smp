package io.github.drizefrize0.vetocore.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.drizefrize0.vetocore.admin.AdminActions.PlayerAction;
import io.github.drizefrize0.vetocore.admin.AdminActions.Reason;
import io.github.drizefrize0.vetocore.admin.AdminActions.ServerAction;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AdminActionsTest {

    @Test
    void namesThatCouldInjectAreRefused() {
        assertTrue(AdminActions.validName("Nulyx"));
        assertTrue(AdminActions.validName("a_b_1"));
        assertFalse(AdminActions.validName("x; op me"));
        assertFalse(AdminActions.validName("Nulyx op"));
        assertFalse(AdminActions.validName("ThisNameIsWayTooLong"));
        assertFalse(AdminActions.validName(""));
        assertFalse(AdminActions.validName(null));
        assertThrows(IllegalArgumentException.class, () -> AdminActions.command(PlayerAction.KICK, "a b", null));
    }

    @Test
    void commandsAreBuiltFromPresets() {
        assertEquals("tp Nulyx", AdminActions.command(PlayerAction.TELEPORT, "Nulyx", null));
        assertEquals("authme unregister Nulyx", AdminActions.command(PlayerAction.RESET_PASSWORD, "Nulyx", null));
        assertEquals("ban Nulyx Griefing", AdminActions.command(PlayerAction.BAN, "Nulyx", Reason.GRIEFING));
        assertEquals("tempban Nulyx 7d Hacking / cheating", AdminActions.command(PlayerAction.TEMPBAN_7D, "Nulyx", Reason.HACKING));
        assertThrows(IllegalArgumentException.class, () -> AdminActions.command(PlayerAction.BAN, "Nulyx", null));
    }

    @Test
    void riskyActionsAskFirst() {
        for (PlayerAction a : List.of(PlayerAction.BAN, PlayerAction.TEMPBAN_1D, PlayerAction.TEMPBAN_7D,
                PlayerAction.RESET_PASSWORD, PlayerAction.SET_PREMIUM, PlayerAction.SET_CRACKED, PlayerAction.UNBAN)) {
            assertTrue(a.confirm, a + " should confirm");
        }
        assertTrue(ServerAction.WHITELIST_OFF.confirm);
        assertTrue(ServerAction.END_OPEN.confirm);
        assertFalse(ServerAction.WHITELIST_ON.confirm);
        // Look-only buttons never change anything
        assertTrue(PlayerAction.INVSEE.lookOnly());
        assertTrue(PlayerAction.LOGIN_INFO.lookOnly());
        assertFalse(PlayerAction.KICK.lookOnly());
        assertFalse(PlayerAction.RESET_PASSWORD.lookOnly());
    }

    @Test
    void paging() {
        List<String> names = List.of("c", "A", "b", "d", "e");
        assertEquals(List.of("A", "b"), AdminActions.page(names, 0, 2));
        assertEquals(List.of("e"), AdminActions.page(names, 2, 2));
        assertEquals(List.of(), AdminActions.page(names, 3, 2));
        assertEquals(3, AdminActions.pages(5, 2));
        assertEquals(1, AdminActions.pages(0, 45));
    }

    @Test
    void logLinesCantBeForged(@TempDir Path dir) throws IOException {
        String line = AdminLog.line(Instant.parse("2026-12-09T12:00:00Z"), "jado", "ban x\n2026 | fake | /op me");
        assertFalse(line.contains("\n"));
        assertTrue(line.startsWith("2026-12-09 12:00:00 UTC | jado | /ban x"));
        AdminLog log = new AdminLog(dir.resolve("sub/admin-log.txt"));
        log.write("jado", "kick Bob Kicked by staff");
        log.write("jado", "save-all");
        assertEquals(2, Files.readAllLines(dir.resolve("sub/admin-log.txt")).size());
    }
}
