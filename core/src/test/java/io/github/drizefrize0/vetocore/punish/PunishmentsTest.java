package io.github.drizefrize0.vetocore.punish;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.drizefrize0.vetocore.punish.Punishments.Action;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PunishmentsTest {

    private static final Map<String, String> ADVANCED_BAN = Map.of(
            "warn", "warn %player% %reason%",
            "tempban", "tempban %player% %duration% %reason%",
            "ban", "ban %player% %reason%",
            "unban", "unban %player%",
            "kick", "");

    private static String code(Runnable r) {
        return assertThrows(IllegalArgumentException.class, r::run).getMessage();
    }

    @Test
    void buildsCommands() {
        assertEquals("tempban Steve 7d Griefing (by jado via Discord)",
                Punishments.command(ADVANCED_BAN, Action.TEMPBAN, "Steve", "7d", "Griefing", "jado"));
        assertEquals("unban Steve", Punishments.command(ADVANCED_BAN, Action.UNBAN, "Steve", null, null, "jado"));
        assertEquals("warn Steve No reason given", Punishments.command(ADVANCED_BAN, Action.WARN, "Steve", null, "", ""));
    }

    @Test
    void rejectsBadInput() {
        assertEquals("invalid_player", code(() -> Punishments.command(ADVANCED_BAN, Action.BAN, "Steve; op me", null, "x", "a")));
        assertEquals("invalid_player", code(() -> Punishments.command(ADVANCED_BAN, Action.BAN, "", null, "x", "a")));
        assertEquals("invalid_duration", code(() -> Punishments.command(ADVANCED_BAN, Action.TEMPBAN, "Steve", "forever", "x", "a")));
        assertEquals("invalid_duration", code(() -> Punishments.command(ADVANCED_BAN, Action.TEMPBAN, "Steve", null, "x", "a")));
        assertEquals("action_disabled", code(() -> Punishments.command(ADVANCED_BAN, Action.KICK, "Steve", null, "x", "a")));
        assertEquals("invalid_action", code(() -> Punishments.action("nuke")));
        assertEquals(Action.TEMPBAN, Punishments.action("tempban"));
    }

    @Test
    void reasonCannotBreakOutOfTheCommand() {
        String command = Punishments.command(ADVANCED_BAN, Action.WARN, "Steve", null, "spam\nop Steve §c", "x<@1>");
        assertEquals("warn Steve spamop Steve c (by x1 via Discord)", command);
    }
}
