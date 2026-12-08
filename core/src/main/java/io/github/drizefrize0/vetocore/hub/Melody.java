package io.github.drizefrize0.vetocore.hub;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A tune written as notes: "E4:1 E4:1 E4:2 R:1 G4:0.5". A note is a name (C to B, with # for sharp)
 * and an octave, then its length in beats; R is a rest. Note blocks cover F#3 to F#5, so every note is
 * turned into a pitch for playSound (0.5 to 2.0) and anything outside that range is moved by octaves.
 * No Minecraft code, so it's unit tested.
 */
public record Melody(String name, List<Note> notes) {

    /** pitch 0 means a rest. start and length are in beats. */
    public record Note(double start, double length, float pitch) {
    }

    private static final String NAMES = "C C#D D#E F F#G G#A A#B ";

    public double beats() {
        return notes.isEmpty() ? 0 : notes.get(notes.size() - 1).start() + notes.get(notes.size() - 1).length();
    }

    public static Melody parse(String name, String text) {
        List<Note> notes = new ArrayList<>();
        double at = 0;
        for (String token : text.trim().split("\\s+")) {
            if (token.isEmpty() || token.equals("|")) {
                continue;
            }
            String[] parts = token.split(":");
            double length = parts.length > 1 ? Double.parseDouble(parts[1]) : 1;
            String note = parts[0].toUpperCase(Locale.ROOT);
            notes.add(new Note(at, length, note.equals("R") ? 0 : pitch(note)));
            at += length;
        }
        return new Melody(name, List.copyOf(notes));
    }

    /** "F#4" -> 1.0 (the note block's middle), one octave up doubles it. */
    static float pitch(String note) {
        int split = note.length() - 1;
        String letter = note.substring(0, split);
        int octave = note.charAt(split) - '0';
        int index = NAMES.indexOf(letter.length() == 1 ? letter + " " : letter);
        if (index < 0 || index % 2 != 0 || octave < 0 || octave > 9) {
            throw new IllegalArgumentException("Not a note: " + note);
        }
        int semis = (octave * 12 + index / 2) - (4 * 12 + 6); // from F#4
        while (semis < -12) {
            semis += 12;
        }
        while (semis > 12) {
            semis -= 12;
        }
        return (float) Math.pow(2, semis / 12.0);
    }
}
