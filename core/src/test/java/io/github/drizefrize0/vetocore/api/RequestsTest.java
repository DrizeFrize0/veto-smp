package io.github.drizefrize0.vetocore.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class RequestsTest {

    @Test
    void bearerTokenMustMatchExactly() {
        assertTrue(Requests.bearerMatches("secret-token", "Bearer secret-token"));
        assertFalse(Requests.bearerMatches("secret-token", "Bearer secret-tokeN"));
        assertFalse(Requests.bearerMatches("secret-token", "secret-token"));
        assertFalse(Requests.bearerMatches("secret-token", null));
        assertFalse(Requests.bearerMatches("", "Bearer "), "an empty token must never let anyone in");
    }

    @Test
    void parsesQueryStrings() {
        Map<String, String> q = Requests.query("discordId=123&name=Steve%20X&flag");
        assertEquals("123", q.get("discordId"));
        assertEquals("Steve X", q.get("name"));
        assertEquals("", q.get("flag"));
        assertTrue(Requests.query(null).isEmpty());
    }

    @Test
    void validatesIds() {
        assertTrue(Requests.isDiscordId("123456789012345678"));
        assertFalse(Requests.isDiscordId("12345"));
        assertFalse(Requests.isDiscordId("12345678901234567a"));
        assertTrue(Requests.isLinkCode("042917"));
        assertTrue(Requests.isLinkCode(" 042917 "));
        assertFalse(Requests.isLinkCode("42917"));
    }

    @Test
    void cleanStripsFormattingAndCutsLength() {
        assertEquals("cRed text", Requests.clean("  §cRed\u0000 text\n ", 32));
        assertEquals("abc", Requests.clean("abcdef", 3));
        assertEquals("", Requests.clean(null, 10));
    }
}
