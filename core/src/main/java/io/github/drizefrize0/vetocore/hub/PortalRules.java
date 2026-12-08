package io.github.drizefrize0.vetocore.hub;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Walk-through portals at the hub: a box of blocks and what happens when you step in.
 * Stored in config hub.portals as "name;world;x1;y1;z1;x2;y2;z2;action". The action is a command the
 * player runs (like "tpr"), or "say:" and a message. Unit tested, no Minecraft code.
 */
public record PortalRules(String name, String world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                          String action) {

    public static PortalRules parse(String line) {
        String[] p = line.split(";", 9);
        if (p.length != 9) {
            return null;
        }
        try {
            int x1 = Integer.parseInt(p[2].trim()), y1 = Integer.parseInt(p[3].trim()), z1 = Integer.parseInt(p[4].trim());
            int x2 = Integer.parseInt(p[5].trim()), y2 = Integer.parseInt(p[6].trim()), z2 = Integer.parseInt(p[7].trim());
            return new PortalRules(p[0].trim(), p[1].trim(), Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2),
                    Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2), p[8].trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public String line() {
        return String.join(";", name, world, "" + minX, "" + minY, "" + minZ, "" + maxX, "" + maxY, "" + maxZ, action);
    }

    public boolean contains(String w, int x, int y, int z) {
        return world.equalsIgnoreCase(w) && x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    /** Replaces the portal with the same name, or adds it. */
    public static List<String> withPortal(List<String> lines, PortalRules portal) {
        List<String> out = new ArrayList<>();
        for (String l : lines) {
            PortalRules p = parse(l);
            if (p == null || !p.name().toLowerCase(Locale.ROOT).equals(portal.name().toLowerCase(Locale.ROOT))) {
                out.add(l);
            }
        }
        out.add(portal.line());
        return out;
    }
}
