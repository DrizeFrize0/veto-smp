package io.github.drizefrize0.vetocore.setup;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Reads a Sponge schematic (.schem, version 2: what spawn/build_xmas_hub.py writes and WorldEdit saves) so
 * VetoCore can paste the hub patches itself, without WorldEdit or a player standing in the right spot.
 * Blocks only: entities and biomes are ignored. No Minecraft code, so it's unit tested.
 */
public record SpongeSchematic(int width, int height, int length, int offsetX, int offsetY, int offsetZ,
                              List<String> palette, int[] blocks) {

    /** /vetosetup patch all pastes these, in this order (the Christmas versions; winter ones by name). */
    public static final List<String> HUB_PATCHES = List.of("square", "notice-board", "hall-of-fame", "plinths", "portals", "mansion");

    /** Block state at x, y, z inside the box (0-based). */
    public String at(int x, int y, int z) {
        return palette.get(blocks[(y * length + z) * width + x]);
    }

    public int volume() {
        return width * height * length;
    }

    public static SpongeSchematic read(InputStream gz) throws IOException {
        DataInputStream in = new DataInputStream(new GZIPInputStream(gz));
        if (in.readUnsignedByte() != 10) {
            throw new IOException("not an NBT compound");
        }
        readString(in);
        @SuppressWarnings("unchecked")
        Map<String, Object> root = (Map<String, Object>) readPayload(in, 10, 0);
        if (root.get("Schematic") instanceof Map<?, ?> inner) {     // version 3 wraps everything once more
            @SuppressWarnings("unchecked")
            Map<String, Object> m = (Map<String, Object>) inner;
            root = m;
        }
        int w = num(root, "Width"), h = num(root, "Height"), l = num(root, "Length");
        if (!(root.get("Palette") instanceof Map<?, ?> pal) || !(root.get("BlockData") instanceof byte[] data)) {
            throw new IOException("only version 2 schematics (Palette + BlockData) are supported");
        }
        String[] names = new String[pal.size()];
        for (Map.Entry<?, ?> e : pal.entrySet()) {
            int idx = ((Number) e.getValue()).intValue();
            if (idx < 0 || idx >= names.length) {
                throw new IOException("bad palette index " + idx);
            }
            names[idx] = (String) e.getKey();
        }
        int[] blocks = new int[w * h * l];
        int pos = 0;
        for (int i = 0; i < blocks.length; i++) {
            int value = 0, shift = 0, b;
            do {
                if (pos >= data.length) {
                    throw new IOException("block data ends early");
                }
                b = data[pos++] & 0xFF;
                value |= (b & 0x7F) << shift;
                shift += 7;
            } while ((b & 0x80) != 0);
            if (value >= names.length) {
                throw new IOException("block index " + value + " outside the palette");
            }
            blocks[i] = value;
        }
        int ox = 0, oy = 0, oz = 0;
        if (root.get("Metadata") instanceof Map<?, ?> meta) {
            ox = meta.get("WEOffsetX") instanceof Number n ? n.intValue() : 0;
            oy = meta.get("WEOffsetY") instanceof Number n ? n.intValue() : 0;
            oz = meta.get("WEOffsetZ") instanceof Number n ? n.intValue() : 0;
        }
        return new SpongeSchematic(w, h, l, ox, oy, oz, Arrays.asList(names), blocks);
    }

    public static SpongeSchematic read(byte[] gz) throws IOException {
        return read(new ByteArrayInputStream(gz));
    }

    private static int num(Map<String, Object> m, String key) throws IOException {
        if (!(m.get(key) instanceof Number n)) {
            throw new IOException("missing " + key);
        }
        return n.intValue() & (m.get(key) instanceof Short ? 0xFFFF : 0xFFFFFFFF);
    }

    private static String readString(DataInputStream in) throws IOException {
        byte[] b = new byte[in.readUnsignedShort()];
        in.readFully(b);
        return new String(b, StandardCharsets.UTF_8);
    }

    private static Object readPayload(DataInputStream in, int type, int depth) throws IOException {
        if (depth > 64) {
            throw new IOException("NBT nested too deep");
        }
        switch (type) {
            case 1: return in.readByte();
            case 2: return in.readShort();
            case 3: return in.readInt();
            case 4: return in.readLong();
            case 5: return in.readFloat();
            case 6: return in.readDouble();
            case 7: {
                int n = in.readInt();
                if (n < 0 || n > 256 * 1024 * 1024) {
                    throw new IOException("byte array too big");
                }
                byte[] b = new byte[n];
                in.readFully(b);
                return b;
            }
            case 8: return readString(in);
            case 9: {
                int t = in.readUnsignedByte();
                int n = in.readInt();
                List<Object> list = new ArrayList<>(Math.max(0, Math.min(n, 4096)));
                for (int i = 0; i < n; i++) {
                    list.add(readPayload(in, t, depth + 1));
                }
                return list;
            }
            case 10: {
                Map<String, Object> m = new HashMap<>();
                while (true) {
                    int t = in.readUnsignedByte();
                    if (t == 0) {
                        return m;
                    }
                    m.put(readString(in), readPayload(in, t, depth + 1));
                }
            }
            case 11: {
                int n = in.readInt();
                int[] a = new int[n];
                for (int i = 0; i < n; i++) {
                    a[i] = in.readInt();
                }
                return a;
            }
            case 12: {
                int n = in.readInt();
                long[] a = new long[n];
                for (int i = 0; i < n; i++) {
                    a[i] = in.readLong();
                }
                return a;
            }
            default: throw new IOException("unknown NBT tag " + type);
        }
    }
}
