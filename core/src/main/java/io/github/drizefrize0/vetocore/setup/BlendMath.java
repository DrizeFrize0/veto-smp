package io.github.drizefrize0.vetocore.setup;

/**
 * Pure maths for {@link HubBlender} (unit tested): how far out the slope reaches and how high the ground is at
 * each step, so the flat hub meets the hills around it with a natural slope instead of a cliff.
 */
public final class BlendMath {

    public static final int MIN_WIDTH = 20;
    public static final int MAX_WIDTH = 64;

    private BlendMath() {
    }

    /** Slope width for a height gap: about 1.7 blocks sideways per block up or down, so grass and snow can lie on it. */
    public static int width(int gap) {
        return Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, (int) Math.ceil(Math.abs(gap) * 1.7)));
    }

    /** Smoothstep: flat where it leaves the hub, flat where it meets the hills, steepest in the middle. */
    public static double ease(double t) {
        double c = Math.max(0, Math.min(1, t));
        return c * c * (3 - 2 * c);
    }

    /** Ground height {@code d} blocks out from the hub edge, going from hub height to natural height. */
    public static int height(int hub, int natural, double d, int width, double noise) {
        double s = ease(d / width);
        double bump = noise * Math.sin(Math.PI * Math.max(0, Math.min(1, d / width)));   // no bumps at either end
        return (int) Math.round(hub + (natural - hub) * s + bump);
    }

    /** Smooth value noise in [-1, 1] from column coords, so the slope isn't a perfect ramp. */
    public static double noise(int x, int z, long seed) {
        double fx = x / 11.0, fz = z / 11.0;
        int ix = (int) Math.floor(fx), iz = (int) Math.floor(fz);
        double tx = ease(fx - ix), tz = ease(fz - iz);
        double a = hash(ix, iz, seed), b = hash(ix + 1, iz, seed), c = hash(ix, iz + 1, seed), d = hash(ix + 1, iz + 1, seed);
        return (a + (b - a) * tx) + ((c + (d - c) * tx) - (a + (b - a) * tx)) * tz;
    }

    private static double hash(int x, int z, long seed) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL);
        h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return ((h & 0xFFFF) / 32767.5) - 1.0;
    }
}
