package io.github.drizefrize0.vetocore.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import org.junit.jupiter.api.Test;

class CommandRulesTest {

    private static final BiPredicate<String, String> WORLDEDIT = (plugin, label) -> plugin.equals("worldedit") && label.equals("/wand");
    /** /tell and /msg are the same command, like in Essentials. */
    private static final BiPredicate<String, String> SAME = (a, b) -> Set.of("msg", "tell").containsAll(Set.of(a, b));

    private final CommandRules rules = new CommandRules(Map.of(
            "player", List.of("msg", "Spawn"), "helper", List.of("mute"), "builder", List.of("worldedit:*")));

    private static boolean runs(String label, Set<String> entries) {
        return CommandRules.runs(label, entries, WORLDEDIT, SAME);
    }

    @Test
    void eachRankGetsItsOwnListOnTopOfThePlayerOne() {
        assertEquals(Set.of("msg", "spawn"), rules.entries(node -> false));
        assertEquals(Set.of("msg", "spawn", "mute"), rules.entries("vetocore.commands.helper"::equals));
    }

    @Test
    void unlistedCommandsAreHiddenAndBlocked() {
        Set<String> player = rules.entries(node -> false);
        for (String label : List.of("mute", "plugins", "/wand", "minecraft:msg", "essentials:spawn")) {
            assertFalse(CommandRules.shown(label, player, WORLDEDIT), label);
            assertFalse(runs(label, player), label);
        }
    }

    @Test
    void otherNamesOfAListedCommandRunButStayOutOfTheList() {
        Set<String> player = rules.entries(node -> false);
        assertTrue(runs("tell", player));
        assertFalse(CommandRules.shown("tell", player, WORLDEDIT));
        assertTrue(CommandRules.shown("spawn", player, WORLDEDIT));
    }

    @Test
    void aWholePluginCanBeListed() {
        Set<String> builder = rules.entries("vetocore.commands.builder"::equals);
        assertTrue(CommandRules.shown("/wand", builder, WORLDEDIT));
        assertFalse(runs("mute", builder));
        assertFalse(runs("worldedit:/wand", builder));
    }

    @Test
    void readsTheCommandName() {
        assertEquals("msg", CommandRules.label("/Msg  Steve hi"));
        assertEquals("/wand", CommandRules.label("//wand"));
        assertEquals("", CommandRules.label("/ plugins"));
        assertEquals("minecraft:me", CommandRules.label("/minecraft:me hi"));
    }

    @Test
    void namesEntriesThatDontExist() {
        assertEquals(List.of("helper: mute"), rules.unknown(name -> !name.equals("mute")));
    }
}
