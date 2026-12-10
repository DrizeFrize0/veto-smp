package io.github.drizefrize0.vetocore.hub;

/** Where TreeTwinkle's sparkles go, without Minecraft code so it's unit tested. */
public final class TreeShape {

    /** Red, green, gold, white, ice blue. */
    public static final int[] COLOURS = {0xFF2A2A, 0x2EE84A, 0xFFC930, 0xFFFFFF, 0x7FD7FF};

    private TreeShape() {
    }

    /**
     * A point on the tree's outside, t = 0 at the bottom branches to 1 at the top, angle in radians. Same cone as
     * build_xmas_hub.py's garland: radius 16.5 at the bottom shrinking to 1.6, from 4 to 44 blocks up; 0.6 outside.
     */
    public static double[] onTree(double t, double angle) {
        double r = 16.5 * (1 - t) + 1.6 + 0.6;
        return new double[] {Math.cos(angle) * r, 4 + t * 40, Math.sin(angle) * r};
    }
}
