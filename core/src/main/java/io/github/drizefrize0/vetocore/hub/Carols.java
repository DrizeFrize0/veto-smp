package io.github.drizefrize0.vetocore.hub;

import java.util.List;

/** Christmas tunes for the hub. All old enough to be public domain (only the melodies, played on note blocks). */
public final class Carols {

    private Carols() {
    }

    public static final List<Melody> ALL = List.of(
            Melody.parse("Jingle Bells",
                    "E4 E4 E4:2 | E4 E4 E4:2 | E4 G4 C4:1.5 D4:0.5 E4:4 | F4 F4 F4:1.5 F4:0.5 F4 E4 E4 E4:0.5 E4:0.5 "
                            + "| E4 D4 D4 E4 D4:2 G4:2 | E4 E4 E4:2 | E4 E4 E4:2 | E4 G4 C4:1.5 D4:0.5 E4:4 "
                            + "| F4 F4 F4:1.5 F4:0.5 F4 E4 E4 E4:0.5 E4:0.5 | G4 G4 F4 D4 C4:4"),
            Melody.parse("We Wish You a Merry Christmas",
                    "D4 | G4 G4:0.5 A4:0.5 G4:0.5 F#4:0.5 | E4 E4 E4 | A4 A4:0.5 B4:0.5 A4:0.5 G4:0.5 | F#4 D4 D4 "
                            + "| B4 B4:0.5 C5:0.5 B4:0.5 A4:0.5 | G4 E4 D4:0.5 D4:0.5 | E4 A4 F#4 | G4:3"),
            Melody.parse("Deck the Halls",
                    "D5:1.5 C5:0.5 B4 A4 | G4 A4 B4 G4 | A4:0.5 B4:0.5 C5:0.5 A4:0.5 B4:1.5 A4:0.5 | G4 F#4 G4:2 "
                            + "| D5:1.5 C5:0.5 B4 A4 | G4 A4 B4 G4 | A4:0.5 B4:0.5 C5:0.5 A4:0.5 B4:1.5 A4:0.5 | G4 F#4 G4:2"),
            Melody.parse("Silent Night",
                    "G4:1.5 A4:0.5 G4 E4:3 | G4:1.5 A4:0.5 G4 E4:3 | D5:2 D5 B4:3 | C5:2 C5 G4:3 "
                            + "| A4:2 A4 C5:1.5 B4:0.5 A4 G4:1.5 A4:0.5 G4 E4:3 | A4:2 A4 C5:1.5 B4:0.5 A4 G4:1.5 A4:0.5 G4 E4:3 "
                            + "| D5:2 D5 F5:1.5 D5:0.5 B4 C5:3 E5:3 | C5 G4 E4 G4:1.5 F4:0.5 D4 C4:6"));
}
