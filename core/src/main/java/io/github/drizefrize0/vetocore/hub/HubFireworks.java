package io.github.drizefrize0.vetocore.hub;

import java.util.Random;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.entity.Firework;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.plugin.Plugin;

/** A short firework show over the hub tree: when the weekly event starts, and with /vetosetup fireworks. */
public final class HubFireworks {

    private static final Color[] COLOURS = {Color.fromRGB(0xFF5252), Color.fromRGB(0x4CAF50), Color.fromRGB(0xFFD54F),
            Color.fromRGB(0x4FC3F7), Color.WHITE};

    private HubFireworks() {
    }

    /** 24 rockets over 12 seconds around the point, about 40 blocks up (the tree is ~45 tall). */
    public static void show(Plugin plugin, Location center) {
        if (center == null) {
            return;
        }
        Random r = new Random();
        for (int i = 0; i < 24; i++) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Location at = center.clone().add(r.nextInt(41) - 20, 30 + r.nextInt(8), r.nextInt(41) - 20);
                Firework fw = at.getWorld().spawn(at, Firework.class);
                FireworkMeta meta = fw.getFireworkMeta();
                meta.addEffect(FireworkEffect.builder()
                        .with(FireworkEffect.Type.values()[r.nextInt(FireworkEffect.Type.values().length)])
                        .withColor(COLOURS[r.nextInt(COLOURS.length)], COLOURS[r.nextInt(COLOURS.length)])
                        .withFade(Color.WHITE).flicker(r.nextBoolean()).trail(true).build());
                meta.setPower(1);
                fw.setFireworkMeta(meta);
            }, i * 10L);
        }
    }
}
