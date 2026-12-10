package io.github.drizefrize0.vetocore.hub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class NbsSongTest {

    /** Little-endian writer, like Note Block Studio. */
    private static final class W {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();

        W b(int v) {
            out.write(v);
            return this;
        }

        W s(int v) {
            out.writeBytes(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort((short) v).array());
            return this;
        }

        W i(int v) {
            out.writeBytes(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array());
            return this;
        }

        W str(String v) {
            byte[] d = v.getBytes(StandardCharsets.UTF_8);
            i(d.length);
            out.writeBytes(d);
            return this;
        }
    }

    private static W header(W w, int tempo) {
        w.str("Jingle").str("Someone").str("Pierpont").str("").s(tempo).b(0).b(0).b(4)
                .i(0).i(0).i(0).i(0).i(0).str("");
        return w;
    }

    @Test
    void readsOpenNbsVersion5() throws IOException {
        W w = new W().s(0).b(5).b(16).s(40).s(2);
        header(w, 1000).b(0).b(0).s(0);
        // tick 0: layer 0 harp F#4 full; layer 1 bell A4 half velocity, panned right, +50 cents
        w.s(1).s(1).b(0).b(45).b(100).b(100).s(0).s(1).b(7).b(48).b(50).b(200).s(50).s(0);
        // tick 8: layer 0, custom instrument 16 (dropped)
        w.s(8).s(1).b(16).b(45).b(100).b(100).s(0).s(0);
        w.s(0);
        // layers: name, lock, volume, stereo
        w.str("melody").b(0).b(100).b(100).str("bells").b(0).b(80).b(100);
        NbsSong song = NbsSong.read(w.out.toByteArray());

        assertEquals("Jingle", song.name());
        assertEquals("Pierpont", song.author());          // the original author wins
        assertEquals(10.0, song.ticksPerSecond());
        assertEquals(41, song.lengthTicks());
        assertEquals(4.1, song.seconds(), 1e-9);
        assertEquals(2, song.notes().size());
        NbsSong.Note harp = song.notes().get(0);
        assertEquals(0, harp.instrument());
        assertEquals(1.0f, harp.pitch(), 1e-6);
        assertEquals(1.0f, harp.volume(), 1e-6);
        NbsSong.Note bell = song.notes().get(1);
        assertEquals("bell", NbsSong.INSTRUMENTS[bell.instrument()]);
        assertEquals((float) Math.pow(2, 3.5 / 12), bell.pitch(), 1e-5);
        assertEquals(0.4f, bell.volume(), 1e-6);           // 80% layer x 50% velocity
        assertEquals(1.0f, bell.pan(), 1e-6);
    }

    @Test
    void readsTheOldFormat() throws IOException {
        W w = new W().s(20).s(1);                           // length 20, 1 layer
        header(w, 500);
        w.s(3).s(1).b(1).b(33).s(0).s(0);                   // tick 2, bass F#3
        w.str("l").b(50);                                   // layer: name, volume
        NbsSong song = NbsSong.read(w.out.toByteArray());
        assertEquals(5.0, song.ticksPerSecond());
        assertEquals(1, song.notes().size());
        assertEquals(2, song.notes().get(0).tick());
        assertEquals(0.5f, song.notes().get(0).pitch(), 1e-6);
        assertEquals(0.5f, song.notes().get(0).volume(), 1e-6);
    }

    @Test
    void movesNotesIntoTheNoteBlockRangeByOctaves() {
        assertEquals(1.0f, NbsSong.pitch(57 + 12, 0) / 2, 1e-6);   // F#6 plays as F#5
        assertEquals(1.0f, NbsSong.pitch(21, 0) * 2, 1e-6);        // F#2 plays as F#3
        assertEquals(2.0f, NbsSong.pitch(57, 0), 1e-6);
    }

    @Test
    void rejectsJunk() {
        assertThrows(IOException.class, () -> NbsSong.read(new byte[] {0, 0, 9}));
        assertThrows(IOException.class, () -> NbsSong.read(new byte[] {1}));
    }
}
