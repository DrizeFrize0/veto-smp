package io.github.drizefrize0.vetocore.hub;

import java.time.LocalDate;

/**
 * The Nice List: points for resting in the AFK lounge (jado's pick, 8 Dec: capped, no money). One point per interval of
 * time in the lounge, up to a daily cap. No Minecraft code, so it's unit tested.
 */
public final class NiceRules {

    /** What we keep on a player: total points, today's points, the day "today" means, seconds towards the next point. */
    public record State(int points, int today, String day, int seconds) {

        public static final State NEW = new State(0, 0, "", 0);

        /** "points;today;day;seconds", or a fresh state for null and anything broken. */
        public static State parse(String stored) {
            String[] p = stored == null ? new String[0] : stored.split(";", -1);
            if (p.length != 4) {
                return NEW;
            }
            try {
                return new State(Math.max(0, Integer.parseInt(p[0])), Math.max(0, Integer.parseInt(p[1])), p[2],
                        Math.max(0, Integer.parseInt(p[3])));
            } catch (NumberFormatException e) {
                return NEW;
            }
        }

        public String store() {
            return points + ";" + today + ";" + day + ";" + seconds;
        }
    }

    private NiceRules() {
    }

    /** One more second in the lounge. secondsPerPoint and dailyCap come from config. */
    public static State tick(State s, LocalDate now, int secondsPerPoint, int dailyCap) {
        State today = onDay(s, now);
        if (today.today() >= dailyCap) {
            return today;
        }
        int seconds = today.seconds() + 1;
        return seconds < secondsPerPoint ? new State(today.points(), today.today(), today.day(), seconds)
                : new State(today.points() + 1, today.today() + 1, today.day(), 0);
    }

    /** The same state, with today's count reset if the day changed. */
    public static State onDay(State s, LocalDate now) {
        return s.day().equals(now.toString()) ? s : new State(s.points(), 0, now.toString(), s.seconds());
    }

    /** "14:05" until the next point. */
    public static String left(State s, int secondsPerPoint) {
        int left = Math.max(0, secondsPerPoint - s.seconds());
        return left / 60 + ":" + String.format("%02d", left % 60);
    }
}
