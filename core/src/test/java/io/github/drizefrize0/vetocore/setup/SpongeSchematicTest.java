package io.github.drizefrize0.vetocore.setup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Test;

class SpongeSchematicTest {

    private static void name(DataOutputStream o, int type, String n) throws IOException {
        o.writeByte(type);
        byte[] b = n.getBytes(StandardCharsets.UTF_8);
        o.writeShort(b.length);
        o.write(b);
    }

    /** A 2x1x2 schematic: air, stone, stone, a block with index 200 (two-byte varint). */
    private static byte[] tiny() throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(raw);
        name(o, 10, "Schematic");
        name(o, 3, "Version"); o.writeInt(2);
        name(o, 2, "Width"); o.writeShort(2);
        name(o, 2, "Height"); o.writeShort(1);
        name(o, 2, "Length"); o.writeShort(2);
        name(o, 11, "Offset"); o.writeInt(3); o.writeInt(0); o.writeInt(0); o.writeInt(0);
        name(o, 10, "Palette");
        for (int i = 0; i <= 200; i++) {
            name(o, 3, i == 0 ? "minecraft:air" : i == 1 ? "minecraft:stone" : "minecraft:block_" + i);
            o.writeInt(i);
        }
        o.writeByte(0);
        name(o, 7, "BlockData");
        byte[] data = {0, 1, 1, (byte) 0xC8, 0x01};
        o.writeInt(data.length); o.write(data);
        name(o, 10, "Metadata");
        name(o, 3, "WEOffsetX"); o.writeInt(-5);
        name(o, 3, "WEOffsetY"); o.writeInt(-7);
        name(o, 3, "WEOffsetZ"); o.writeInt(9);
        o.writeByte(0);
        name(o, 9, "Tags"); o.writeByte(8); o.writeInt(1); o.writeShort(2); o.write("hi".getBytes(StandardCharsets.UTF_8));
        o.writeByte(0);
        ByteArrayOutputStream gz = new ByteArrayOutputStream();
        try (GZIPOutputStream g = new GZIPOutputStream(gz)) {
            g.write(raw.toByteArray());
        }
        return gz.toByteArray();
    }

    @Test
    void readsBlocksPaletteAndOffset() throws IOException {
        SpongeSchematic s = SpongeSchematic.read(tiny());
        assertEquals(2, s.width());
        assertEquals(1, s.height());
        assertEquals(2, s.length());
        assertEquals(-5, s.offsetX());
        assertEquals(-7, s.offsetY());
        assertEquals(9, s.offsetZ());
        assertEquals("minecraft:air", s.at(0, 0, 0));
        assertEquals("minecraft:stone", s.at(1, 0, 0));
        assertEquals("minecraft:stone", s.at(0, 0, 1));
        assertEquals("minecraft:block_200", s.at(1, 0, 1));
    }

    @Test
    void rejectsGarbage() {
        assertThrows(IOException.class, () -> SpongeSchematic.read(new byte[] {1, 2, 3}));
    }

    @Test
    void readsTheRealHubPatches() throws IOException {
        Path dir = Path.of("..", "spawn", "patches");
        for (String n : SpongeSchematic.HUB_PATCHES) {
            Path f = dir.resolve(n + ".schem");
            assertTrue(Files.isRegularFile(f), "missing " + f);
            try (InputStream in = Files.newInputStream(f)) {
                SpongeSchematic s = SpongeSchematic.read(in);
                assertTrue(s.volume() > 1000, n);
                assertEquals(-7, s.offsetY(), n + ": pastes from the spawn point (one above the ground)");
                assertTrue(s.palette().contains("minecraft:air"), n);
            }
        }
    }
}
