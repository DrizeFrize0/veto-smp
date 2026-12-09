package io.github.drizefrize0.vetocore.hub;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Real recorded Christmas songs at the hub (radio.yml + the optional music pack). On join VetoCore offers the
 * music pack; players who load it hear the songs while they're within the radius of hub.center, one after
 * another, each player on their own playlist so nobody walks in halfway through a song. Leaving the hub or
 * /music stops it. The "Jukebox/Note Blocks" slider sets the volume.
 */
public final class HubRadio implements Listener {

    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("vetosmp-music-pack".getBytes(StandardCharsets.UTF_8));
    private static final long GAP_MILLIS = 3000;

    private record Listening(int track, long endsAt) {
    }

    private final JavaPlugin plugin;
    private final Supplier<Location> center;
    private final NamespacedKey mutedKey;
    private final Set<UUID> packLoaded = new HashSet<>();
    private final Map<UUID, Listening> listening = new HashMap<>();
    private final Map<UUID, Integer> nextTrack = new HashMap<>();
    private RadioSpec spec = RadioSpec.NONE;

    public HubRadio(JavaPlugin plugin, Supplier<Location> center, NamespacedKey mutedKey) {
        this.plugin = plugin;
        this.center = center;
        this.mutedKey = mutedKey;
        reload();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 40L, 20L);
    }

    public boolean active() {
        return spec.active();
    }

    /** Reads radio.yml again and offers the (new) pack to everyone online. Returns problems, if any. */
    public List<String> reload() {
        List<String> problems = new ArrayList<>();
        File file = new File(plugin.getDataFolder(), "radio.yml");
        if (!file.isFile()) {
            spec = RadioSpec.NONE;
            return problems;
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        spec = RadioSpec.parse(toMap(yml), problems);
        problems.forEach(p -> plugin.getLogger().warning("radio.yml: " + p));
        stopAll();
        packLoaded.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            offer(p);
        }
        plugin.getLogger().info("Hub radio: " + spec.tracks().size() + " tracks" + (spec.active() ? "" : " (off)"));
        return problems;
    }

    public int trackCount() {
        return spec.tracks().size();
    }

    private void offer(Player p) {
        if (!spec.active()) {
            return;
        }
        String url = spec.packUrl(Bukkit.getServer().getResourcePack());
        if (url.isEmpty()) {
            return;
        }
        p.addResourcePack(PACK_ID, url, spec.sha1Bytes(),
                "Christmas music for the hub (optional). /music turns it off any time.", false);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        // A tick or two after the main pack, so the client queues them in order.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) {
                offer(p);
            }
        }, 40L);
    }

    @EventHandler
    public void onPack(PlayerResourcePackStatusEvent event) {
        if (!PACK_ID.equals(event.getID())) {
            return;
        }
        if (event.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) {
            packLoaded.add(event.getPlayer().getUniqueId());
        } else if (event.getStatus() != PlayerResourcePackStatusEvent.Status.ACCEPTED
                && event.getStatus() != PlayerResourcePackStatusEvent.Status.DOWNLOADED) {
            packLoaded.remove(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        packLoaded.remove(id);
        listening.remove(id);
        nextTrack.remove(id);
    }

    /** /music off: stop now. */
    public void stop(Player p) {
        Listening l = listening.remove(p.getUniqueId());
        if (l != null && l.track() < spec.tracks().size()) {
            p.stopSound(spec.tracks().get(l.track()).sound(), SoundCategory.RECORDS);
        }
    }

    public String nowPlaying(Player p) {
        Listening l = listening.get(p.getUniqueId());
        return l == null || l.track() >= spec.tracks().size() ? null : spec.tracks().get(l.track()).title();
    }

    public boolean hasPack(Player p) {
        return packLoaded.contains(p.getUniqueId());
    }

    private void stopAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            stop(p);
        }
        listening.clear();
    }

    private void tick() {
        Location hub = center.get();
        if (hub == null || !spec.active()) {
            return;
        }
        long now = System.currentTimeMillis();
        double r2 = (double) spec.radius() * spec.radius();
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            boolean inHub = p.getWorld().equals(hub.getWorld()) && p.getLocation().distanceSquared(hub) <= r2;
            boolean wants = inHub && packLoaded.contains(id)
                    && !p.getPersistentDataContainer().has(mutedKey, PersistentDataType.BYTE);
            Listening l = listening.get(id);
            if (!wants) {
                if (l != null) {
                    stop(p);
                }
                continue;
            }
            if (l != null && now < l.endsAt()) {
                continue;
            }
            int track = nextTrack.getOrDefault(id, (int) (Math.random() * spec.tracks().size())) % spec.tracks().size();
            RadioSpec.Track t = spec.tracks().get(track);
            p.playSound(p, t.sound(), SoundCategory.RECORDS, 1f, 1f);
            p.sendActionBar(Component.text("♪ " + t.title() + (t.credit().isEmpty() ? "" : "  ·  " + t.credit()),
                    NamedTextColor.GRAY));
            listening.put(id, new Listening(track, now + t.seconds() * 1000L + GAP_MILLIS));
            nextTrack.put(id, track + 1);
        }
    }

    private static Map<String, Object> toMap(ConfigurationSection s) {
        Map<String, Object> out = new HashMap<>();
        for (String key : s.getKeys(false)) {
            Object v = s.get(key);
            if (v instanceof ConfigurationSection c) {
                out.put(key, toMap(c));
            } else if (v instanceof List<?> list) {
                List<Object> items = new ArrayList<>();
                for (Object o : list) {
                    items.add(o instanceof ConfigurationSection c ? toMap(c) : o);
                }
                out.put(key, items);
            } else {
                out.put(key, v);
            }
        }
        return out;
    }
}
