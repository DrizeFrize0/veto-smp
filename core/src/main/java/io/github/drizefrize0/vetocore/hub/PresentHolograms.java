package io.github.drizefrize0.vetocore.hub;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Supplier;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The floating text over the hidden presents. Each player sees their own: "right-click to open" or "found". It only exists
 * while someone is close, and walls hide it, so it never gives a hiding place away. Never saved with the world.
 */
final class PresentHolograms {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final double NEAR = 9;

    private record Pair(TextDisplay open, TextDisplay done) {
    }

    private final Plugin plugin;
    private final Supplier<List<String>> presents;
    private final BiPredicate<Player, String> found;
    private final Map<String, Pair> alive = new HashMap<>();
    private final Set<Entity> popups = new HashSet<>();

    PresentHolograms(Plugin plugin, Supplier<List<String>> presents, BiPredicate<Player, String> found) {
        this.plugin = plugin;
        this.presents = presents;
        this.found = found;
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 60L, 10L);
    }

    /** The middle of the space over a present's lid, or null if its world isn't loaded. */
    private static Location above(String key) {
        String[] p = key.split(",");
        World w = p.length == 4 ? Bukkit.getWorld(p[0]) : null;
        return w == null ? null : new Location(w, Integer.parseInt(p[1]) + 0.5, Integer.parseInt(p[2]) + 1.45, Integer.parseInt(p[3]) + 0.5);
    }

    private void refresh() {
        Set<String> wanted = new HashSet<>();
        for (String key : presents.get()) {
            Location at = above(key);
            if (at == null || !at.isChunkLoaded()) {
                continue;
            }
            for (Player p : at.getNearbyPlayers(NEAR)) {
                wanted.add(key);
                Pair pair = alive.get(key);
                if (pair == null || !pair.open().isValid() || !pair.done().isValid()) {
                    remove(pair);
                    pair = new Pair(text(at, "<#FFD54F><b>HIDDEN PRESENT</b><newline><white>Right-click to open", 0.8f),
                            text(at, "<#7EE2A8><b>FOUND</b><newline><gray>/presents to see how many are left", 0.6f));
                    alive.put(key, pair);
                }
                boolean has = found.test(p, key);
                p.showEntity(plugin, has ? pair.done() : pair.open());
                p.hideEntity(plugin, has ? pair.open() : pair.done());
            }
        }
        alive.entrySet().removeIf(e -> {
            if (wanted.contains(e.getKey())) {
                return false;
            }
            remove(e.getValue());
            return true;
        });
    }

    private TextDisplay text(Location at, String mini, float scale) {
        return at.getWorld().spawn(at, TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setVisibleByDefault(false);
            d.text(MINI.deserialize(mini));
            d.setBillboard(Display.Billboard.CENTER);
            d.setBackgroundColor(Color.fromARGB(0));
            d.setShadowed(true);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(0.25f);
            d.setTransformation(size(scale, 0));
        });
    }

    private static Transformation size(float scale, float up) {
        return new Transformation(new Vector3f(0, up, 0), new Quaternionf(), new Vector3f(scale), new Quaternionf());
    }

    /** "5 / 14" floats up out of the present you just opened. Only you see it. */
    void pop(Player p, String key, int n, int total) {
        Location at = above(key);
        if (at == null) {
            return;
        }
        TextDisplay d = text(at.add(0, 0.7, 0), "<#FFD54F><b>" + n + " / " + total + "</b><newline><white>"
                + (n == total ? "You found them all!" : total - n + " still hidden"), 0.3f);
        popups.add(d);
        p.showEntity(plugin, d);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(20);
            d.setTransformation(size(1.5f, 0.5f));
        }, 2L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            popups.remove(d);
            d.remove();
        }, 80L);
    }

    void stop() {
        alive.values().forEach(PresentHolograms::remove);
        alive.clear();
        popups.forEach(Entity::remove);
        popups.clear();
    }

    private static void remove(Pair pair) {
        if (pair != null) {
            pair.open().remove();
            pair.done().remove();
        }
    }
}
