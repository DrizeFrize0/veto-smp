package io.github.drizefrize0.vetocore.anticheat;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Stops Discord from getting 40 alerts a minute for one player. The first alert for a player + check
 * goes out straight away; more within {@code window} are counted and folded into the next one that
 * goes out. Pure logic, unit tested.
 */
public final class AlertThrottle {

    /** An alert that should be sent now. {@code folded} = alerts swallowed since the last one sent. */
    public record Send(int folded) {
    }

    private record State(Instant lastSent, int folded) {
    }

    private final Duration window;
    private final Map<String, State> states = new HashMap<>();

    public AlertThrottle(Duration window) {
        this.window = window;
    }

    public synchronized Optional<Send> offer(String player, String check, Instant now) {
        String key = player.toLowerCase(java.util.Locale.ROOT) + "|" + check.toLowerCase(java.util.Locale.ROOT);
        State state = states.get(key);
        if (state != null && now.isBefore(state.lastSent().plus(window))) {
            states.put(key, new State(state.lastSent(), state.folded() + 1));
            return Optional.empty();
        }
        states.put(key, new State(now, 0));
        if (states.size() > 2000) {
            states.values().removeIf(s -> !now.isBefore(s.lastSent().plus(window)));
        }
        return Optional.of(new Send(state == null ? 0 : state.folded()));
    }
}
