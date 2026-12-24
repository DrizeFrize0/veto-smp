package io.github.drizefrize0.vetocore.share;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The words that show something in chat, and spotting a player's name in a message. No Minecraft code, so it's unit tested. */
public final class ShareWords {

    public enum Kind { ITEM, INV, ENDER }

    /** [item] / [i], [inv] / [inventory], [ender] / [ec], in any case. */
    public static final Pattern WORDS = Pattern.compile("\\[(item|i|inv|inventory|ender|ec)]", Pattern.CASE_INSENSITIVE);

    private ShareWords() {
    }

    /** Which thing a matched word (with or without its brackets) shows. */
    public static Kind kind(String word) {
        return switch (word.replace("[", "").replace("]", "").toLowerCase(Locale.ROOT)) {
            case "item", "i" -> Kind.ITEM;
            case "inv", "inventory" -> Kind.INV;
            default -> Kind.ENDER;
        };
    }

    public static Set<Kind> find(String message) {
        Set<Kind> found = EnumSet.noneOf(Kind.class);
        Matcher matcher = WORDS.matcher(message);
        while (matcher.find()) {
            found.add(kind(matcher.group(1)));
        }
        return found;
    }

    /** Matches a player's whole name, with or without an @ in front. "Steve" is not in "Steven". */
    public static Pattern mention(String name) {
        return Pattern.compile("(?<![A-Za-z0-9_])@?" + Pattern.quote(name) + "(?![A-Za-z0-9_])", Pattern.CASE_INSENSITIVE);
    }
}
