package io.github.drizefrize0.vetocore.hub;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * plugins/VetoCore/radio.yml: real recorded songs for the hub, from an optional music resource pack that
 * VetoCore sends on join (resourcepack/music_pack.py writes both). No Minecraft code, so it's unit tested.
 *
 * <pre>
 * pack-url: http://host:8790/VetoSMP-music.zip   # empty = next to the main pack (server.properties)
 * pack-sha1: 0123...                              # 40 hex characters
 * radius: 110                                     # blocks from hub.center
 * tracks:
 *   - id: jingle_bells        # sound veto:music.jingle_bells in the pack
 *     title: Jingle Bells
 *     credit: Kevin MacLeod · freepd.com · CC0
 *     seconds: 152
 * </pre>
 */
public record RadioSpec(String packUrl, String packSha1, int radius, List<Track> tracks) {

    public record Track(String id, String title, String credit, int seconds) {
        public String sound() {
            return "veto:music." + id;
        }
    }

    public static final RadioSpec NONE = new RadioSpec("", "", 110, List.of());

    public boolean active() {
        return !tracks.isEmpty() && packSha1.matches("[0-9a-f]{40}");
    }

    public static RadioSpec parse(Map<String, ?> m, List<String> problems) {
        if (m == null) {
            return NONE;
        }
        String url = m.get("pack-url") == null ? "" : String.valueOf(m.get("pack-url")).trim();
        if (!url.isEmpty() && !url.matches("https?://[^\\s\"']{3,300}")) {
            problems.add("pack-url must be an http(s) address");
            url = "";
        }
        String sha = m.get("pack-sha1") == null ? "" : String.valueOf(m.get("pack-sha1")).trim().toLowerCase();
        if (!sha.matches("[0-9a-f]{40}")) {
            problems.add("pack-sha1 must be 40 hex characters");
        }
        int radius = m.get("radius") instanceof Number n ? Math.max(8, Math.min(512, n.intValue())) : 110;
        List<Track> tracks = new ArrayList<>();
        if (m.get("tracks") instanceof List<?> list) {
            for (Object o : list) {
                if (!(o instanceof Map<?, ?> t)) {
                    problems.add("a track is not a section");
                    continue;
                }
                String id = String.valueOf(t.get("id"));
                if (!id.matches("[a-z0-9_]{1,40}")) {
                    problems.add("track id '" + id + "': lowercase letters, digits and _ only");
                    continue;
                }
                if (!(t.get("seconds") instanceof Number s) || s.intValue() <= 0 || s.intValue() > 1800) {
                    problems.add(id + ": seconds must be 1-1800");
                    continue;
                }
                String title = t.get("title") == null ? id : String.valueOf(t.get("title"));
                String credit = t.get("credit") == null ? "" : String.valueOf(t.get("credit"));
                tracks.add(new Track(id, title, credit, s.intValue()));
            }
        }
        return new RadioSpec(url, sha, radius, List.copyOf(tracks));
    }

    /** The music pack's address: pack-url, or the main pack's folder + VetoSMP-music.zip. */
    public String packUrl(String mainPackUrl) {
        if (!packUrl.isEmpty()) {
            return packUrl;
        }
        if (mainPackUrl == null || !mainPackUrl.matches("https?://.+")) {
            return "";
        }
        String noQuery = mainPackUrl.split("[?#]", 2)[0];
        return noQuery.substring(0, noQuery.lastIndexOf('/') + 1) + "VetoSMP-music.zip";
    }

    public byte[] sha1Bytes() {
        byte[] out = new byte[20];
        for (int i = 0; i < 20; i++) {
            out[i] = (byte) Integer.parseInt(packSha1.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }
}
