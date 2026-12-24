package io.github.drizefrize0.vetocore.commands;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * Which commands a player may see and run: the lists in commands.yml. No Minecraft code,
 * so it's unit tested.
 *
 * Everyone gets the "player" list. Every other list needs {@code vetocore.commands.<list>} (luckperms-setup.txt gives
 * those to the ranks). A list entry is a command name, or "plugin:*" for every command of that plugin.
 * This only ever takes commands away: the command's own permission still has to say yes too.
 */
public final class CommandRules {

    public static final String EVERYONE = "player";
    public static final String NODE = "vetocore.commands.";
    /** No filter at all (owner). */
    public static final String ALL = NODE + "all";

    private final Map<String, List<String>> lists;

    public CommandRules(Map<String, List<String>> lists) {
        this.lists = lists;
    }

    /** The entries this player gets, from every list they have. */
    public Set<String> entries(Predicate<String> hasPermission) {
        Set<String> out = new LinkedHashSet<>();
        lists.forEach((name, entries) -> {
            if (name.equals(EVERYONE) || hasPermission.test(NODE + name)) {
                entries.forEach(e -> out.add(e.toLowerCase(Locale.ROOT)));
            }
        });
        return out;
    }

    /** Shown in tab-complete: only names that are written in a list, so /msg shows but /emsg and /etell don't. */
    public static boolean shown(String label, Set<String> entries, BiPredicate<String, String> fromPlugin) {
        String name = label.toLowerCase(Locale.ROOT);
        return !name.contains(":") && (entries.contains(name) || pluginEntry(name, entries, fromPlugin));
    }

    /**
     * May run: a listed name, or another name of the same command (typing /tell works because /msg is listed).
     * "plugin:command" is never OK: it's how people get around a blocked or replaced command.
     */
    public static boolean runs(String label, Set<String> entries, BiPredicate<String, String> fromPlugin,
                               BiPredicate<String, String> sameCommand) {
        String name = label.toLowerCase(Locale.ROOT);
        if (name.contains(":")) {
            return false;
        }
        return shown(name, entries, fromPlugin)
                || entries.stream().anyMatch(e -> !e.endsWith(":*") && sameCommand.test(e, name));
    }

    private static boolean pluginEntry(String name, Set<String> entries, BiPredicate<String, String> fromPlugin) {
        for (String entry : entries) {
            if (entry.endsWith(":*") && fromPlugin.test(entry.substring(0, entry.length() - 2), name)) {
                return true;
            }
        }
        return false;
    }

    /** "/Msg  Steve hi" -> "msg". "//wand" -> "/wand", WorldEdit's own name for it. Empty if there's no command. */
    public static String label(String message) {
        String text = message.startsWith("/") ? message.substring(1) : message;
        int end = 0;
        while (end < text.length() && !Character.isWhitespace(text.charAt(end))) {
            end++;
        }
        return text.substring(0, end).toLowerCase(Locale.ROOT);
    }

    /** Lists with an entry that isn't a command on this server: a typo, or a plugin that's gone. */
    public List<String> unknown(Predicate<String> exists) {
        List<String> out = new ArrayList<>();
        lists.forEach((name, entries) -> entries.stream().filter(e -> !e.endsWith(":*") && !exists.test(e))
                .forEach(e -> out.add(name + ": " + e)));
        return out;
    }
}
