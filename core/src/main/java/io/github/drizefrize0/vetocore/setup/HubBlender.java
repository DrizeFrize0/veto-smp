package io.github.drizefrize0.vetocore.setup;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.TreeType;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * /vetosetup blend [confirm]: reshapes the ground in a ring around the hub so it slopes into the hills
 * (jado, 9 Dec: the hub looked like a pit with grey stone walls). For every column outside the hub square it
 * reads the natural ground a little further out, then builds a smooth slope from hub height to that height:
 * digs away hillside (and the trees on it) where the hill is higher, fills with stone, dirt and snow where the
 * land is lower. Corners are rounded. Then plants spruces on the new slope. Spread over ticks.
 *
 * The hub square comes from the generator: the paste point (hub.center) is the spawn, 30 blocks south of the
 * tree, the square is 195 x 195 around the tree, and the hub floor is one block under hub.center.
 */
public final class HubBlender {

    private static final int HALF = 97;          // build_xmas_hub.py R
    private static final int TREE_DZ = -30;     // tree = spawn + (0, -30)  (build_xmas_hub.py SPAWN)
    private static final int COLUMNS_PER_TICK = 600;
    private static final int CLEAR_ABOVE = 24;   // trees and overhangs above the new ground are removed up to here

    private final JavaPlugin plugin;
    private final Supplier<Location> hubCenter;
    private boolean busy;

    public HubBlender(JavaPlugin plugin, Supplier<Location> hubCenter) {
        this.plugin = plugin;
        this.hubCenter = hubCenter;
    }

    private record Column(int x, int z, int target, Material top, boolean tree) {
    }

    public void command(CommandSender sender, String[] args) {
        Location c = hubCenter.get();
        if (c == null) {
            sender.sendMessage(Component.text("hub.center isn't set. Run /vetosetup hub first.", NamedTextColor.RED));
            return;
        }
        if (plugin.getConfig().getInt("hub.plaza-offset", TREE_DZ) != TREE_DZ) {
            sender.sendMessage(Component.text("Blend only fits Mayor's Square. This hub (hub.plaza-offset) is underground: "
                    + "it would tear up the land above it.", NamedTextColor.RED));
            return;
        }
        if (args.length < 2 || !args[1].equalsIgnoreCase("confirm")) {
            sender.sendMessage(Component.text("This reshapes the land up to " + BlendMath.MAX_WIDTH
                    + " blocks around the hub so it slopes into the hills. Take a backup first. Then: /vetosetup blend confirm",
                    NamedTextColor.GOLD));
            return;
        }
        if (busy) {
            sender.sendMessage(Component.text("A blend is already running.", NamedTextColor.RED));
            return;
        }
        busy = true;
        World w = c.getWorld();
        int x0 = c.getBlockX() - HALF, x1 = c.getBlockX() + HALF;
        int z0 = c.getBlockZ() + TREE_DZ - HALF, z1 = c.getBlockZ() + TREE_DZ + HALF;
        int hub = c.getBlockY() - 1;
        long seed = w.getSeed();
        Random rnd = new Random(seed ^ 1225L);

        // Plan first (reads only), from untouched land, so later columns don't read our own changes.
        List<Column> plan = new ArrayList<>();
        int R = BlendMath.MAX_WIDTH;
        int[] stats = new int[3];   // dug, filled, max gap
        for (int x = x0 - R; x <= x1 + R; x++) {
            for (int z = z0 - R; z <= z1 + R; z++) {
                int px = Math.max(x0, Math.min(x1, x)), pz = Math.max(z0, Math.min(z1, z));
                double d = Math.hypot(x - px, z - pz);
                if (d <= 0 || d > R) {
                    continue;
                }
                double ux = (x - px) / d, uz = (z - pz) / d;
                // natural height just past the widest slope, in the same direction
                int sx = (int) Math.round(px + ux * (R + 4)), sz = (int) Math.round(pz + uz * (R + 4));
                int natural = ground(w, sx, sz);
                int width = BlendMath.width(natural - hub);
                // Meet the land where the slope actually ends, not just the far sample: a dip or rise in between
                // otherwise leaves a step where the slope stops (Pi, 9 Dec: 10-block drop at south +24).
                for (int pass = 0; pass < 2; pass++) {
                    int ex = (int) Math.round(px + ux * (width + 1)), ez = (int) Math.round(pz + uz * (width + 1));
                    natural = ground(w, ex, ez);
                    width = BlendMath.width(natural - hub);
                }
                if (d > width) {
                    continue;
                }
                stats[2] = Math.max(stats[2], Math.abs(natural - hub));
                int target = BlendMath.height(hub, natural, d, width, 2.0 * BlendMath.noise(x, z, seed));
                double t = d / width;
                Material top = t < 0.45 + 0.15 * BlendMath.noise(x + 500, z, seed) ? Material.SNOW_BLOCK : topOf(w, sx, sz);
                boolean tree = t > 0.25 && t < 0.95 && rnd.nextInt(70) == 0;
                plan.add(new Column(x, z, target, top, tree));
            }
        }
        sender.sendMessage(Component.text("Blending " + plan.size() + " columns around the hub (biggest height gap "
                + stats[2] + ")...", NamedTextColor.GRAY));
        step(sender, w, plan, 0, stats);
    }

    private void step(CommandSender sender, World w, List<Column> plan, int from, int[] stats) {
        int end = Math.min(plan.size(), from + COLUMNS_PER_TICK);
        for (int i = from; i < end; i++) {
            shape(w, plan.get(i), stats);
        }
        if (end < plan.size()) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> step(sender, w, plan, end, stats), 1L);
            return;
        }
        int trees = 0;
        for (Column col : plan) {
            if (col.tree() && w.generateTree(new Location(w, col.x(), col.target() + 1, col.z()), TreeType.REDWOOD)) {
                trees++;
            }
        }
        busy = false;
        String msg = "Hub blended: " + stats[0] + " columns dug down, " + stats[1] + " filled up, " + trees + " spruces planted.";
        plugin.getLogger().info(msg);
        sender.sendMessage(Component.text(msg + " Walk around the edge and check it.", NamedTextColor.AQUA));
    }

    private void shape(World w, Column col, int[] stats) {
        int x = col.x(), z = col.z(), t = col.target();
        int now = ground(w, x, z);
        // clear everything above the new ground: hillside, trees, snow layers, overhangs
        int top = Math.max(now, t) + CLEAR_ABOVE;
        for (int y = t + 1; y <= Math.min(top, w.getMaxHeight() - 1); y++) {
            Block b = w.getBlockAt(x, y, z);
            if (!b.getType().isAir() && b.getType() != Material.WATER) {
                b.setType(Material.AIR, false);
            }
        }
        if (now > t) {
            stats[0]++;
        } else if (now < t) {
            stats[1]++;
        }
        // fill from the old ground (or a few blocks under the new top) up to the new top
        for (int y = Math.min(now + 1, t - 3); y <= t; y++) {
            Block b = w.getBlockAt(x, y, z);
            Material m = y == t ? col.top() : (y >= t - 3 ? Material.DIRT : Material.STONE);
            if (y < t - 3 && !b.getType().isAir() && b.getType() != Material.WATER) {
                continue;   // keep the real underground (ores, caves' walls) below the top layers
            }
            b.setType(m, false);
        }
        if (col.top() == Material.GRASS_BLOCK || col.top() == Material.PODZOL) {
            Block above = w.getBlockAt(x, t + 1, z);
            if ((x * 31 + z * 17) % 4 == 0) {
                above.setType(Material.SNOW, false);
            }
        }
    }

    /** Natural ground: highest solid block that isn't a tree, plant or snow layer. */
    static int ground(World w, int x, int z) {
        int y = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        while (y > w.getMinHeight()) {
            Material m = w.getBlockAt(x, y, z).getType();
            if (m.isSolid() && !Tag.LOGS.isTagged(m) && !Tag.LEAVES.isTagged(m) && m != Material.SNOW
                    && m != Material.POWDER_SNOW && !m.name().endsWith("_MUSHROOM_BLOCK")) {
                return y;
            }
            y--;
        }
        return y;
    }

    private static Material topOf(World w, int x, int z) {
        Material m = w.getBlockAt(x, ground(w, x, z), z).getType();
        return switch (m) {
            case GRASS_BLOCK, PODZOL, SNOW_BLOCK, COARSE_DIRT, SAND, GRAVEL, STONE, MOSS_BLOCK -> m;
            case DIRT, ROOTED_DIRT, MUD -> Material.COARSE_DIRT;
            default -> Material.GRASS_BLOCK;
        };
    }
}
