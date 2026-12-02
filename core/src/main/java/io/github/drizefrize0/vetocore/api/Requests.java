package io.github.drizefrize0.vetocore.api;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Small helpers for the HTTP API that don't need Minecraft, so they can be unit tested. */
public final class Requests {

    private static final Pattern DISCORD_ID = Pattern.compile("\\d{17,20}");
    private static final Pattern LINK_CODE = Pattern.compile("\\d{6}");

    private Requests() {
    }

    /** Checks an "Authorization: Bearer <token>" header in constant time. */
    public static boolean bearerMatches(String expectedToken, String header) {
        if (expectedToken == null || expectedToken.isEmpty() || header == null || !header.startsWith("Bearer ")) {
            return false;
        }
        byte[] expected = expectedToken.getBytes(StandardCharsets.UTF_8);
        byte[] given = header.substring("Bearer ".length()).trim().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, given);
    }

    public static Map<String, String> query(String rawQuery) {
        Map<String, String> params = new HashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return params;
        }
        for (String pair : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            String key = eq < 0 ? pair : pair.substring(0, eq);
            String value = eq < 0 ? "" : pair.substring(eq + 1);
            params.put(URLDecoder.decode(key, StandardCharsets.UTF_8), URLDecoder.decode(value, StandardCharsets.UTF_8));
        }
        return params;
    }

    public static boolean isDiscordId(String value) {
        return value != null && DISCORD_ID.matcher(value).matches();
    }

    public static boolean isLinkCode(String value) {
        return value != null && LINK_CODE.matcher(value.trim()).matches();
    }

    /** Strips control characters and section signs, trims, and cuts to a max length. */
    public static String clean(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        value.codePoints()
                .filter(c -> !Character.isISOControl(c) && c != '§')
                .forEach(out::appendCodePoint);
        String cleaned = out.toString().trim();
        return cleaned.length() <= maxLength ? cleaned : cleaned.substring(0, maxLength);
    }
}
