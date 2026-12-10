package io.github.drizefrize0.vetocore.hub;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Twinkling coloured lights on the hub tree (jado, 10 Dec). The glowing bulbs are blocks in the schematic; this
 * adds small red, green, gold and white sparkles over the branches, the colours no glowing block has. A handful of
 * particles every half second, and only while someone is near the tree, so it costs the Pi next to nothing.
 * Config: hub.tree-twinkle (true/false).
 */
public final class TreeTwinkle {

    private final JavaPlugin plugin;
    private final Supplier<Location> center;

    public TreeTwinkle(JavaPlugin plugin, Supplier<Location> center) {
        this.plugin = plugin;
        this.center = center;
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 60L, 10L);
    }

    private void tick() {
        if (!plugin.getConfig().getBoolean("hub.tree-twinkle", true)) {
            return;
        }
        Location c = center.get();
        if (c == null) {
            return;
        }
        World w = c.getWorld();
        Location tree = c.clone().add(0, 0, PetRules.TREE_DZ);
        if (!tree.isChunkLoaded() || w.getNearbyPlayers(tree, 64).isEmpty()) {
            return;
        }
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < 14; i++) {
            double t = Math.sqrt(rnd.nextDouble());          // more near the wide bottom, where there's more tree
            double[] p = TreeShape.onTree(1 - t, rnd.nextDouble() * Math.PI * 2);
            Color col = Color.fromRGB(TreeShape.COLOURS[rnd.nextInt(TreeShape.COLOURS.length)]);
            w.spawnParticle(Particle.DUST, tree.clone().add(p[0], p[1], p[2]), 1, 0, 0, 0, 0,
                    new Particle.DustOptions(col, 1.6f));
        }
    }
}
