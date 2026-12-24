package io.github.drizefrize0.vetocore.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the clickable parts of a Discord message: links, and "[image]" labels that open the file. Unit tested. */
final class DiscordText {

    /** @param url what a click opens, or null for normal text */
    record Part(String text, String url) {
    }

    private static final Pattern LINK = Pattern.compile("https?://[^\\s<>\"]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern DISCORD_FILE = Pattern.compile("https://(cdn\\.discordapp\\.com|media\\.discordapp\\.net)/[^\\s\"]+");

    private DiscordText() {
    }

    static boolean isDiscordFile(String url) {
        return url != null && DISCORD_FILE.matcher(url).matches();
    }

    /** @param files label in the message, like "[image]", to the file's address */
    static List<Part> split(String message, Map<String, String> files) {
        StringBuilder pattern = new StringBuilder(LINK.pattern());
        files.keySet().forEach(label -> pattern.append('|').append(Pattern.quote(label)));
        Matcher matcher = Pattern.compile(pattern.toString(), Pattern.CASE_INSENSITIVE).matcher(message);
        List<Part> parts = new ArrayList<>();
        int at = 0;
        while (matcher.find()) {
            if (matcher.start() > at) {
                parts.add(new Part(message.substring(at, matcher.start()), null));
            }
            String text = matcher.group();
            parts.add(new Part(text, files.getOrDefault(text, text.startsWith("[") ? null : text)));
            at = matcher.end();
        }
        if (at < message.length()) {
            parts.add(new Part(message.substring(at), null));
        }
        return parts;
    }
}
