package io.github.drizefrize0.vetocore.hub;

import java.util.List;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Plays the carols on note-block bells to everyone near the hub, one song after another with a short
 * pause between. /music turns it off or on for yourself (remembered on the player).
 * Players hear it in the "Jukebox/Note Blocks" volume slider, so they can turn it down there too.
 */
public final class HubMusic implements CommandExecutor {

    private static final int TICKS_PER_BEAT = 6;      // ~100 beats a minute
    private static final int PAUSE_TICKS = 20 * 6;

    private final Supplier<Location> center;
    private final Supplier<Integer> radius;
    private final Supplier<Boolean> enabled;
    private final NamespacedKey mutedKey;
    private final List<Melody> songs = Carols.ALL;
    private int song;
    private long tick;
    private int noteIndex;
    private HubRadio radio;

    public HubMusic(Plugin plugin, Supplier<Location> center, Supplier<Integer> radius, Supplier<Boolean> enabled) {
        this.center = center;
        this.radius = radius;
        this.enabled = enabled;
        this.mutedKey = new NamespacedKey(plugin, "music_off");
        Bukkit.getScheduler().runTaskTimer(plugin, this::step, 100L, 1L);
    }

    public NamespacedKey mutedKey() {
        return mutedKey;
    }

    /** Real songs (radio.yml + music pack). While it has tracks, the bell carols stay quiet. */
    public void setRadio(HubRadio radio) {
        this.radio = radio;
    }

    private void step() {
        Location hub = center.get();
        if (hub == null || !enabled.get() || radio != null && radio.active()) {
            return;
        }
        Melody melody = songs.get(song);
        long end = Math.round(melody.beats() * TICKS_PER_BEAT);
        if (tick >= end + PAUSE_TICKS) {
            song = (song + 1) % songs.size();
            tick = 0;
            noteIndex = 0;
            return;
        }
        while (noteIndex < melody.notes().size()
                && Math.round(melody.notes().get(noteIndex).start() * TICKS_PER_BEAT) <= tick) {
            Melody.Note note = melody.notes().get(noteIndex++);
            if (note.pitch() > 0) {
                play(hub, note.pitch());
            }
        }
        tick++;
    }

    private void play(Location hub, float pitch) {
        double r2 = (double) radius.get() * radius.get();
        for (Player p : hub.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(hub) > r2
                    || p.getPersistentDataContainer().has(mutedKey, PersistentDataType.BYTE)) {
                continue;
            }
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, SoundCategory.RECORDS, 0.6f, pitch);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, SoundCategory.RECORDS, 0.25f, pitch);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload") && radio != null) {
            if (!sender.hasPermission("vetocore.setup")) {
                sender.sendMessage(Component.text("Admins only.", NamedTextColor.RED));
                return true;
            }
            List<String> problems = radio.reload();
            sender.sendMessage(Component.text("Hub radio: " + radio.trackCount() + " tracks"
                    + (problems.isEmpty() ? "." : ", problems: " + String.join("; ", problems)),
                    problems.isEmpty() ? NamedTextColor.AQUA : NamedTextColor.GOLD));
            return true;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Players only.");
            return true;
        }
        boolean real = radio != null && radio.active();
        var data = p.getPersistentDataContainer();
        if (data.has(mutedKey, PersistentDataType.BYTE)) {
            data.remove(mutedKey);
            if (real && !radio.hasPack(p) && !radio.playsWithoutPack()) {
                p.sendMessage(Component.text("♫ Hub music on, but you didn't load the music pack. Rejoin and accept it to hear the songs.",
                        NamedTextColor.GOLD));
            } else {
                p.sendMessage(Component.text(real ? "♫ Hub music on. The next song starts in a moment."
                        : "♫ Hub music on. Now playing: " + songs.get(song).name(), NamedTextColor.AQUA));
            }
        } else {
            data.set(mutedKey, PersistentDataType.BYTE, (byte) 1);
            if (real) {
                radio.stop(p);
            }
            p.sendMessage(Component.text("♫ Hub music off. /music to turn it back on.", NamedTextColor.GRAY));
        }
        return true;
    }
}
