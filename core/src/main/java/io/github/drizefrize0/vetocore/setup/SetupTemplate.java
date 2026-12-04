package io.github.drizefrize0.vetocore.setup;

/** Fills in /vetosetup command templates. No Minecraft code, so it's unit tested. */
public final class SetupTemplate {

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
}
