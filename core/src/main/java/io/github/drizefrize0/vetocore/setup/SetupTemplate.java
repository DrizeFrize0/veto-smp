package io.github.drizefrize0.vetocore.setup;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fills in /vetosetup command templates. No Minecraft code, so it's unit tested. */
public final class SetupTemplate {

    private static final Pattern OFFSET = Pattern.compile("%([xyz])([+-]\\d+(?:\\.\\d+)?)?%");

    private SetupTemplate() {
    }

    /** Fills %world%, %x%, %z% (overworld spawn) and %nx%, %nz% (the same spot in the Nether, /8). */
    public static String fill(String template, String world, int x, int z) {
        String line = template
                .replace("%world%", world)
                .replace("%nx%", Integer.toString(Math.floorDiv(x, 8)))
                .replace("%nz%", Integer.toString(Math.floorDiv(z, 8)))
                .replace("%x%", Integer.toString(x))
                .replace("%z%", Integer.toString(z))
                .trim();
        return line.startsWith("/") ? line.substring(1) : line;
    }

    /**
     * Fills a hub setup line: %world%, and %x% %y% %z% = the paste point, with an optional offset such as
     * %x+12%, %z-30% or %x+3.5% (block centres for NPCs). The generator writes these, so NPCs and holograms land on the right blocks.
     */
    public static String fillHub(String template, String world, int x, int y, int z) {
        Matcher m = OFFSET.matcher(template.replace("%world%", world));
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            int base = switch (m.group(1)) {
                case "x" -> x;
                case "y" -> y;
                default -> z;
            };
            double value = base + (m.group(2) == null ? 0 : Double.parseDouble(m.group(2)));
            String text = value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value);
            m.appendReplacement(out, text);
        }
        m.appendTail(out);
        String line = out.toString().trim();
        return line.startsWith("/") ? line.substring(1) : line;
    }

    /** x, y, z, yaw, pitch of a filled "tp @s x y z yaw pitch" line, or null for any other command. */
    public static double[] teleport(String line) {
        String[] p = (line.startsWith("/") ? line.substring(1) : line).split("\\s+");
        if (p.length != 7 || !p[0].equals("tp") || !p[1].equals("@s")) {
            return null;
        }
        double[] out = new double[5];
        try {
            for (int i = 0; i < 5; i++) {
                out[i] = Double.parseDouble(p[i + 2]);
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return out;
    }

    /** The name in a "setwarp name" line, or null for any other command. */
    public static String warpName(String line) {
        String[] p = (line.startsWith("/") ? line.substring(1) : line).split("\\s+");
        return p.length == 2 && p[0].equals("setwarp") ? p[1] : null;
    }

    /** The command lines of a hub file: blank lines and # comments are skipped. */
    public static List<String> lines(List<String> file) {
        List<String> out = new ArrayList<>();
        for (String line : file) {
            String t = line.trim();
            if (!t.isEmpty() && !t.startsWith("#")) {
                out.add(t);
            }
        }
        return out;
    }
}
