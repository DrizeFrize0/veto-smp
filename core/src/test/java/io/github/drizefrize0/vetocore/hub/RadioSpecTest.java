package io.github.drizefrize0.vetocore.hub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RadioSpecTest {

    private static final String SHA = "5f11458a0123456789abcdef0123456789abcdef";

    @Test
    void readsTracks() {
        List<String> problems = new ArrayList<>();
        RadioSpec r = RadioSpec.parse(Map.of("pack-sha1", SHA, "radius", 90, "tracks", List.of(
                Map.of("id", "jingle_bells", "title", "Jingle Bells", "credit", "Kevin MacLeod · CC0", "seconds", 152),
                Map.of("id", "Bad Id", "seconds", 10),
                Map.of("id", "no_length"))), problems);
        assertTrue(r.active());
        assertEquals(1, r.tracks().size());
        assertEquals("veto:music.jingle_bells", r.tracks().get(0).sound());
        assertEquals(90, r.radius());
        assertEquals(2, problems.size());
        assertEquals(20, r.sha1Bytes().length);
        assertEquals((byte) 0x5f, r.sha1Bytes()[0]);
    }

    @Test
    void packUrlDefaultsNextToTheMainPack() {
        RadioSpec r = RadioSpec.parse(Map.of("pack-sha1", SHA), new ArrayList<>());
        assertEquals("http://1.2.3.4:8790/VetoSMP-music.zip", r.packUrl("http://1.2.3.4:8790/VetoSMP.zip?v=3"));
        assertEquals("", r.packUrl(""));
        assertFalse(r.active());     // no tracks
        RadioSpec own = RadioSpec.parse(Map.of("pack-sha1", SHA, "pack-url", "https://vetosmp.net/pack/m.zip"), new ArrayList<>());
        assertEquals("https://vetosmp.net/pack/m.zip", own.packUrl("http://x/VetoSMP.zip"));
    }

    @Test
    void missingFileIsOff() {
        assertFalse(RadioSpec.parse(null, new ArrayList<>()).active());
    }
}
