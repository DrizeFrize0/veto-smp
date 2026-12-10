package io.github.drizefrize0.vetocore.hub;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * A Note Block Studio song (.nbs, the old format and OpenNBS versions 1 to 5), read into a flat list of notes
 * that HubRadio plays with the game's own note block sounds. Nothing is downloaded by the player and no
 * recording is shipped. No Minecraft code, so it's unit tested.
 *
 * <p>Format: https://opennbs.org/nbs (all numbers little-endian, strings are an int length + bytes).
 */
public record NbsSong(String name, String author, double ticksPerSecond, int lengthTicks, List<Note> notes) {

    /** The 16 vanilla instruments in NBS order. Custom instruments (16+) are dropped. */
    public static final String[] INSTRUMENTS = {"harp", "bass", "basedrum", "snare", "hat", "guitar", "flute", "bell",
        "chime", "xylophone", "iron_xylophone", "cow_bell", "didgeridoo", "bit", "banjo", "pling"};

    /**
     * tick: when it plays. instrument: index into INSTRUMENTS. pitch: for playSound (0.5 to 2.0).
     * volume: 0 to 1 (layer volume x note velocity). pan: -1 (left) to 1 (right).
     */
    public record Note(int tick, int instrument, float pitch, float volume, float pan) {
    }

    public double seconds() {
        return lengthTicks / ticksPerSecond;
    }

    public static NbsSong read(byte[] data) throws IOException {
        try {
            return parse(ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN));
        } catch (RuntimeException e) {
            throw new IOException("not a valid .nbs file (" + e.getClass().getSimpleName() + ")", e);
        }
    }

    private static NbsSong parse(ByteBuffer b) throws IOException {
        int first = b.getShort() & 0xFFFF;
        int version = 0;
        int length;
        if (first == 0) {
            version = b.get() & 0xFF;
            if (version > 5) {
                throw new IOException("nbs version " + version + " is newer than this reader (5)");
            }
            b.get();                                      // vanilla instrument count
            length = version >= 3 ? b.getShort() & 0xFFFF : 0;
        } else {
            length = first;
        }
        int layerCount = b.getShort() & 0xFFFF;
        String name = str(b);
        String author = str(b);
        String original = str(b);
        str(b);                                           // description
        double tps = (b.getShort() & 0xFFFF) / 100.0;
        if (tps <= 0 || tps > 100) {
            throw new IOException("tempo " + tps + " ticks/s is not sensible");
        }
        b.get();                                          // auto-save
        b.get();                                          // auto-save minutes
        b.get();                                          // time signature
        b.getInt();                                       // minutes spent
        b.getInt();                                       // left clicks
        b.getInt();                                       // right clicks
        b.getInt();                                       // blocks added
        b.getInt();                                       // blocks removed
        str(b);                                           // imported midi file
        if (version >= 4) {
            b.get();                                      // loop on/off
            b.get();                                      // max loop count
            b.getShort();                                 // loop start
        }

        record Raw(int tick, int layer, int instrument, int key, int velocity, int pan, int fine) {
        }
        List<Raw> raw = new ArrayList<>();
        int maxLayer = 0;
        int tick = -1;
        int lastTick = 0;
        for (int jumps = b.getShort() & 0xFFFF; jumps != 0; jumps = b.getShort() & 0xFFFF) {
            tick += jumps;
            int layer = -1;
            for (int lj = b.getShort() & 0xFFFF; lj != 0; lj = b.getShort() & 0xFFFF) {
                layer += lj;
                int instrument = b.get() & 0xFF;
                int key = b.get() & 0xFF;
                int velocity = 100;
                int pan = 100;
                int fine = 0;
                if (version >= 4) {
                    velocity = b.get() & 0xFF;
                    pan = b.get() & 0xFF;
                    fine = b.getShort();
                }
                raw.add(new Raw(tick, layer, instrument, key, velocity, pan, fine));
                maxLayer = Math.max(maxLayer, layer);
                lastTick = tick;
            }
        }

        // Layers: volume (0-100) and stereo (0-200, 100 = centre). Older files and missing layers count as full.
        int layers = Math.max(layerCount, maxLayer + 1);
        int[] layerVol = new int[layers];
        int[] layerPan = new int[layers];
        java.util.Arrays.fill(layerVol, 100);
        java.util.Arrays.fill(layerPan, 100);
        for (int i = 0; i < layerCount && b.remaining() > 4; i++) {
            str(b);                                       // layer name
            if (version >= 4) {
                b.get();                                  // locked
            }
            layerVol[i] = b.get() & 0xFF;
            if (version >= 2) {
                layerPan[i] = b.get() & 0xFF;
            }
        }

        List<Note> notes = new ArrayList<>(raw.size());
        for (Raw r : raw) {
            if (r.instrument >= INSTRUMENTS.length) {
                continue;
            }
            float volume = Math.min(100, layerVol[r.layer]) / 100f * Math.min(100, r.velocity) / 100f;
            if (volume <= 0) {
                continue;
            }
            float pan = Math.max(-1f, Math.min(1f, ((r.pan - 100) + (layerPan[r.layer] - 100)) / 100f));
            notes.add(new Note(r.tick, r.instrument, pitch(r.key, r.fine), volume, pan));
        }
        String title = !name.isBlank() ? name : "";
        String by = !original.isBlank() ? original : author;
        return new NbsSong(title, by, tps, Math.max(length, lastTick) + 1, List.copyOf(notes));
    }

    /**
     * NBS key 33 is F#3 (note block pitch 0.5), 45 is F#4 (1.0), 57 is F#5 (2.0). fine is in cents.
     * Notes outside the note block's two octaves are moved by whole octaves, so they keep their name.
     */
    public static float pitch(int key, int fine) {
        double semis = key - 45 + fine / 100.0;
        while (semis < -12.0001) {
            semis += 12;
        }
        while (semis > 12.0001) {
            semis -= 12;
        }
        return (float) Math.pow(2, semis / 12.0);
    }

    private static String str(ByteBuffer b) throws IOException {
        int n = b.getInt();
        if (n < 0 || n > b.remaining()) {
            throw new IOException("bad string length " + n);
        }
        byte[] s = new byte[n];
        b.get(s);
        return new String(s, StandardCharsets.UTF_8);
    }
}
