package io.github.drizefrize0.vetocore.showcase;

import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What showcase.yml asks for: text, item and block displays plus click boxes, placed relative to the hub
 * centre. No Minecraft code, so it's unit tested. Showcase turns these into real entities.
 *
 * <pre>
 * displays:
 *   top_playtime:            # id: also the entity tag, so a rerun never makes duplicates
 *     type: text             # text | item | block | click
 *     at: [40.5, 10.6, -43.98]   # x y z from hub.center
 *     yaw: 0                 # which way it faces, like a player's yaw (0 = south, 180 = north)
 *     text: ["&lt;b&gt;TOP PLAYTIME", "%vetocore_top_playtime_1%"]   # MiniMessage, placeholders allowed
 *     scale: 0.9
 *     line-width: 200        # pixels before text wraps
 *     background: "#00000000"    # ARGB
 *     shadow: true
 *     align: center          # left | center | right
 *     refresh: 60            # seconds between text updates, 0 = never
 *     item: clock            # item displays
 *     block: grass_block     # block displays
 *     spin: 8                # seconds per full turn, 0 = still
 *     bob: 0.1               # blocks up and down, 0 = still
 *     brightness: 15         # 0-15 fixed light, -1 = world light
 *     size: [1.0, 1.0]       # click boxes: width, height
 *     command: mayor         # click boxes: run as the player who clicks
 *     view: 48               # blocks it can be seen from
 *     hand: minute           # block displays: a clock hand (hour | minute) turning on the dial it faces
 *     hand-size: [0.12, 2.6] # clock hands: thickness, length in blocks
 *     zone: Asia/Amman       # clock hands: whose time
 *     glow: "#FF5252"        # text/item/block: glowing outline in this colour (seen through nothing, like Glowing)
 *     billboard: center      # fixed | center (always faces you) | vertical (turns left/right only)
 * </pre>
 */
public final class ShowcaseSpec {

    public enum Type { TEXT, ITEM, BLOCK, CLICK }

    public enum Align { LEFT, CENTER, RIGHT }

    public enum Billboard { FIXED, CENTER, VERTICAL }

    public record Entry(String id, Type type, double x, double y, double z, float yaw, float pitch,
                        List<String> text, String item, String block, double scale, int lineWidth, int background,
                        boolean shadow, Align align, int refreshSeconds, double spinSeconds, double bob,
                        int brightness, double width, double height, String command, double view,
                        String hand, double handWidth, double handLength, ZoneId zone,
                        Integer glow, Billboard billboard) {

        public boolean animated() {
            return spinSeconds > 0 || bob > 0;
        }

        public boolean isHand() {
            return hand != null;
        }
    }

    private ShowcaseSpec() {
    }

    /** Reads the "displays" section. Bad entries are skipped and explained in problems, the rest still load. */
    public static List<Entry> parse(Map<String, ?> displays, List<String> problems) {
        List<Entry> out = new ArrayList<>();
        if (displays == null) {
            return out;
        }
        for (Map.Entry<String, ?> e : displays.entrySet()) {
            String id = e.getKey();
            if (!id.matches("[a-z0-9_]{1,48}")) {
                problems.add(id + ": ids are lowercase letters, digits and _ only");
                continue;
            }
            if (!(e.getValue() instanceof Map<?, ?> m)) {
                problems.add(id + ": not a section");
                continue;
            }
            try {
                out.add(entry(id, m));
            } catch (IllegalArgumentException ex) {
                problems.add(id + ": " + ex.getMessage());
            }
        }
        return out;
    }

    private static Entry entry(String id, Map<?, ?> m) {
        Type type = switch (str(m, "type", "text").toLowerCase(Locale.ROOT)) {
            case "text" -> Type.TEXT;
            case "item" -> Type.ITEM;
            case "block" -> Type.BLOCK;
            case "click" -> Type.CLICK;
            default -> throw new IllegalArgumentException("type must be text, item, block or click");
        };
        List<Double> at = numbers(m.get("at"));
        if (at.size() != 3) {
            throw new IllegalArgumentException("at needs [x, y, z]");
        }
        List<String> text = new ArrayList<>();
        Object t = m.get("text");
        if (t instanceof List<?> lines) {
            lines.forEach(l -> text.add(String.valueOf(l)));
        } else if (t != null) {
            text.add(String.valueOf(t));
        }
        String item = str(m, "item", null);
        String block = str(m, "block", null);
        String command = str(m, "command", null);
        if (type == Type.TEXT && text.isEmpty()) {
            throw new IllegalArgumentException("text displays need text");
        }
        if (type == Type.ITEM && item == null) {
            throw new IllegalArgumentException("item displays need item");
        }
        if (type == Type.BLOCK && block == null) {
            throw new IllegalArgumentException("block displays need block");
        }
        String hand = str(m, "hand", null);
        if (hand != null) {
            hand = hand.toLowerCase(Locale.ROOT);
            if (type != Type.BLOCK || !(hand.equals("hour") || hand.equals("minute"))) {
                throw new IllegalArgumentException("hand must be hour or minute, on a block display");
            }
        }
        List<Double> handSize = numbers(m.get("hand-size"));
        ZoneId zone;
        try {
            zone = ZoneId.of(str(m, "zone", "Asia/Amman"));
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("zone is not a time zone");
        }
        if (type == Type.CLICK && command == null) {
            throw new IllegalArgumentException("click boxes need command");
        }
        List<Double> size = numbers(m.get("size"));
        double scale = num(m, "scale", 1.0);
        if (scale <= 0 || scale > 16) {
            throw new IllegalArgumentException("scale must be between 0 and 16");
        }
        Align align = switch (str(m, "align", "center").toLowerCase(Locale.ROOT)) {
            case "left" -> Align.LEFT;
            case "right" -> Align.RIGHT;
            default -> Align.CENTER;
        };
        Integer glow = null;
        String glowText = str(m, "glow", null);
        if (glowText != null) {
            if (type == Type.CLICK) {
                throw new IllegalArgumentException("click boxes can't glow");
            }
            glow = argb(glowText) & 0xFFFFFF;
        }
        Billboard billboard = switch (str(m, "billboard", "fixed").toLowerCase(Locale.ROOT)) {
            case "fixed" -> Billboard.FIXED;
            case "center" -> Billboard.CENTER;
            case "vertical" -> Billboard.VERTICAL;
            default -> throw new IllegalArgumentException("billboard must be fixed, center or vertical");
        };
        return new Entry(id, type, at.get(0), at.get(1), at.get(2), (float) num(m, "yaw", 0), (float) num(m, "pitch", 0),
                List.copyOf(text), item, block, scale, (int) num(m, "line-width", 200),
                argb(str(m, "background", "#00000000")), bool(m, "shadow", true), align,
                (int) Math.max(0, num(m, "refresh", 0)), Math.max(0, num(m, "spin", 0)), Math.max(0, num(m, "bob", 0)),
                (int) Math.max(-1, Math.min(15, num(m, "brightness", -1))),
                size.size() == 2 ? size.get(0) : 1.0, size.size() == 2 ? size.get(1) : 1.0, command,
                Math.max(4, num(m, "view", 48)), hand,
                handSize.size() == 2 ? handSize.get(0) : 0.12, handSize.size() == 2 ? handSize.get(1) : 2.0, zone,
                glow, billboard);
    }

    /**
     * How far round the dial a hand is, in radians clockwise from 12. The minute hand moves every second
     * (smooth); the hour hand creeps with the minutes, like a real clock.
     */
    public static double handAngle(LocalTime t, String hand) {
        double minutes = t.getMinute() + t.getSecond() / 60.0;
        double frac = "hour".equals(hand) ? ((t.getHour() % 12) + minutes / 60.0) / 12.0 : minutes / 60.0;
        return frac * Math.PI * 2;
    }

    /** "#AARRGGBB" or "#RRGGBB" (opaque). */
    static int argb(String s) {
        String h = s.startsWith("#") ? s.substring(1) : s;
        if (!h.matches("[0-9a-fA-F]{6}|[0-9a-fA-F]{8}")) {
            throw new IllegalArgumentException("colours must be #RRGGBB or #AARRGGBB");
        }
        long v = Long.parseLong(h, 16);
        return (int) (h.length() == 6 ? 0xFF000000L | v : v);
    }

    /** Spin angle in radians at a server tick, for a full turn every secondsPerTurn. */
    public static float spinAngle(long tick, double secondsPerTurn) {
        if (secondsPerTurn <= 0) {
            return 0f;
        }
        double turns = (tick / 20.0) / secondsPerTurn;
        return (float) ((turns - Math.floor(turns)) * Math.PI * 2);
    }

    /** Up-and-down offset in blocks at a server tick: one slow bob every 4 seconds. */
    public static double bobOffset(long tick, double amplitude) {
        return amplitude <= 0 ? 0 : amplitude * Math.sin(tick / 20.0 / 4.0 * Math.PI * 2);
    }

    private static String str(Map<?, ?> m, String key, String def) {
        Object v = m.get(key);
        return v == null ? def : String.valueOf(v);
    }

    private static double num(Map<?, ?> m, String key, double def) {
        Object v = m.get(key);
        if (v == null) {
            return def;
        }
        if (v instanceof Number n) {
            return n.doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(v));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + " must be a number");
        }
    }

    private static boolean bool(Map<?, ?> m, String key, boolean def) {
        Object v = m.get(key);
        return v == null ? def : v instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(v));
    }

    private static List<Double> numbers(Object v) {
        List<Double> out = new ArrayList<>();
        if (v instanceof List<?> list) {
            for (Object o : list) {
                if (!(o instanceof Number n)) {
                    throw new IllegalArgumentException("expected numbers, got " + o);
                }
                out.add(n.doubleValue());
            }
        }
        return out;
    }
}
