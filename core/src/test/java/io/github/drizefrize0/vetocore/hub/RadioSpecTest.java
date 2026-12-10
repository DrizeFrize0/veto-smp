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
    void noteBlockCoversNeedNoPack() {
        List<String> problems = new ArrayList<>();
        RadioSpec r = RadioSpec.parse(Map.of("tracks", List.of(
                Map.of("id", "last_christmas", "title", "Last Christmas", "nbs", "last_christmas.nbs"),
                Map.of("id", "sneaky", "nbs", "../../secret.nbs"))), problems);
        assertTrue(r.active());
        assertFalse(r.needsPack());
        assertEquals(1, r.tracks().size());
        assertTrue(r.tracks().get(0).noteBlocks());
        assertEquals(List.of("sneaky: nbs must be a file name ending in .nbs (no folders)"), problems);
        assertEquals(212, r.withTracks(List.of(r.tracks().get(0).withSeconds(212))).tracks().get(0).seconds());
    }

    @Test
    void mixedPlaylistStillNeedsThePack() {
        RadioSpec r = RadioSpec.parse(Map.of("tracks", List.of(
                Map.of("id", "silent_night", "seconds", 240),
                Map.of("id", "last_christmas", "nbs", "last_christmas.nbs"))), new ArrayList<>());
        assertTrue(r.needsPack());
        assertFalse(r.active());   // recordings but no pack-sha1
    }

    @Test
    void missingFileIsOff() {
        assertFalse(RadioSpec.parse(null, new ArrayList<>()).active());
    }
}
