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
 * Christmas songs at the hub: real recordings (radio.yml + the optional music pack) and note block covers
 * (.nbs files in plugins/VetoCore/songs, played with the game's own sounds, so they need no pack). On join VetoCore offers the
 * music pack; players who load it hear the songs while they're within the radius of hub.center, one after
 * another, each player on their own playlist so nobody walks in halfway through a song. Leaving the hub or
 * /music stops it. The "Jukebox/Note Blocks" slider sets the volume.
 */
public final class HubRadio implements Listener {

    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("vetosmp-music-pack".getBytes(StandardCharsets.UTF_8));
    private static final long GAP_MILLIS = 3000;

    /** startedAt and cursor are for note block songs: when it began and the next note to play. */
    private static final class Listening {
        final int track;
        final long endsAt;
        final long startedAt;
        int cursor;

        Listening(int track, long endsAt, long startedAt) {
            this.track = track;
            this.endsAt = endsAt;
            this.startedAt = startedAt;
        }
    }

    private final JavaPlugin plugin;
    private final Supplier<Location> center;
    private final NamespacedKey mutedKey;
    private final Set<UUID> packLoaded = new HashSet<>();
    private final Map<UUID, Listening> listening = new HashMap<>();
    private final Map<UUID, Integer> nextTrack = new HashMap<>();
    private RadioSpec spec = RadioSpec.NONE;
    private Map<String, NbsSong> songs = Map.of();

    public HubRadio(JavaPlugin plugin, Supplier<Location> center, NamespacedKey mutedKey) {
        this.plugin = plugin;
        this.center = center;
        this.mutedKey = mutedKey;
        reload();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 40L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::playNotes, 41L, 1L);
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
        RadioSpec parsed = RadioSpec.parse(toMap(yml), problems);
        // Note block covers: read each .nbs from plugins/VetoCore/songs and take its length from the file.
        File folder = new File(plugin.getDataFolder(), "songs");
        Map<String, NbsSong> loaded = new HashMap<>();
        List<RadioSpec.Track> kept = new ArrayList<>();
        for (RadioSpec.Track t : parsed.tracks()) {
            if (!t.noteBlocks()) {
                kept.add(t);
                continue;
            }
            File f = new File(folder, t.nbs());
            try {
                NbsSong song = NbsSong.read(java.nio.file.Files.readAllBytes(f.toPath()));
                if (song.notes().isEmpty()) {
                    problems.add(t.id() + ": " + t.nbs() + " has no notes");
                    continue;
                }
                loaded.put(t.id(), song);
                kept.add(t.withSeconds((int) Math.ceil(song.seconds())));
            } catch (java.io.IOException e) {
                problems.add(t.id() + ": songs/" + t.nbs() + " " + (f.isFile() ? e.getMessage() : "is missing"));
            }
        }
        spec = parsed.withTracks(kept);
        songs = Map.copyOf(loaded);
        problems.forEach(p -> plugin.getLogger().warning("radio.yml: " + p));
        stopAll();
        packLoaded.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            offer(p);
        }
        plugin.getLogger().info("Hub radio: " + spec.tracks().size() + " tracks (" + songs.size() + " note block)"
                + (spec.active() ? "" : " (off)"));
        return problems;
    }

    public int trackCount() {
        return spec.tracks().size();
    }

    /** True when some songs play without the music pack (note block covers). */
    public boolean playsWithoutPack() {
        return spec.active() && !songs.isEmpty();
    }

    private void offer(Player p) {
        if (!spec.active() || !spec.needsPack()) {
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
        if (l != null && l.track < spec.tracks().size() && !spec.tracks().get(l.track).noteBlocks()) {
            p.stopSound(spec.tracks().get(l.track).sound(), SoundCategory.RECORDS);
        }
    }

    public String nowPlaying(Player p) {
        Listening l = listening.get(p.getUniqueId());
        return l == null || l.track >= spec.tracks().size() ? null : spec.tracks().get(l.track).title();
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
            boolean hasPack = packLoaded.contains(id);
            boolean wants = inHub && (hasPack || !songs.isEmpty())
                    && !p.getPersistentDataContainer().has(mutedKey, PersistentDataType.BYTE);
            Listening l = listening.get(id);
            if (!wants) {
                if (l != null) {
                    stop(p);
                }
                continue;
            }
            if (l != null && now < l.endsAt) {
                continue;
            }
            int size = spec.tracks().size();
            int track = nextTrack.getOrDefault(id, (int) (Math.random() * size)) % size;
            // Without the music pack, skip the recordings and play the note block covers.
            for (int tries = 0; tries < size && !hasPack && !spec.tracks().get(track).noteBlocks(); tries++) {
                track = (track + 1) % size;
            }
            RadioSpec.Track t = spec.tracks().get(track);
            if (!hasPack && !t.noteBlocks()) {
                continue;
            }
            if (!t.noteBlocks()) {
                p.playSound(p, t.sound(), SoundCategory.RECORDS, 1f, 1f);
            }
            p.sendActionBar(Component.text("♪ " + t.title() + (t.credit().isEmpty() ? "" : "  ·  " + t.credit()),
                    NamedTextColor.GRAY));
            listening.put(id, new Listening(track, now + t.seconds() * 1000L + GAP_MILLIS, now));
            nextTrack.put(id, track + 1);
        }
    }

    /** Every tick: play the notes that are due for each player listening to a note block cover. */
    private void playNotes() {
        if (songs.isEmpty() || listening.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Listening> e : listening.entrySet()) {
            Listening l = e.getValue();
            if (l.track >= spec.tracks().size()) {
                continue;
            }
            NbsSong song = songs.get(spec.tracks().get(l.track).id());
            if (song == null || l.cursor >= song.notes().size()) {
                continue;
            }
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) {
                continue;
            }
            double due = (now - l.startedAt) / 1000.0 * song.ticksPerSecond();
            Location ear = p.getEyeLocation();
            double yaw = Math.toRadians(ear.getYaw());
            double rx = -Math.cos(yaw);                       // the player's right-hand side
            double rz = -Math.sin(yaw);
            while (l.cursor < song.notes().size() && song.notes().get(l.cursor).tick() <= due) {
                NbsSong.Note n = song.notes().get(l.cursor++);
                if (due - n.tick() > song.ticksPerSecond()) {
                    continue;                                 // a lag spike: skip notes over a second late
                }
                Location at = ear.clone().add(rx * n.pan() * 2, 0, rz * n.pan() * 2);
                p.playSound(at, "minecraft:block.note_block." + NbsSong.INSTRUMENTS[n.instrument()],
                        SoundCategory.RECORDS, n.volume(), n.pitch());
            }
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
