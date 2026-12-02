package io.github.drizefrize0.vetocore.link;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Short-lived 6-digit codes that a player types into Discord to prove they own a Minecraft account.
 * Codes live only in memory: a restart just means the player runs /link again.
 */
public final class LinkCodes {

    public record Pending(UUID uuid, String name, Instant expiresAt) {
    }

    private final Map<String, Pending> byCode = new HashMap<>();
    private final Map<UUID, String> codeByPlayer = new HashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final Clock clock;
    private final Duration ttl;

    public LinkCodes(Clock clock, Duration ttl) {
        this.clock = clock;
        this.ttl = ttl;
    }

    /** Creates a fresh code for the player. Any older code for the same player stops working. */
    public synchronized String create(UUID uuid, String name) {
        purgeExpired();
        String old = codeByPlayer.remove(uuid);
        if (old != null) {
            byCode.remove(old);
        }
        String code;
        do {
            code = String.format("%06d", random.nextInt(1_000_000));
        } while (byCode.containsKey(code));
        byCode.put(code, new Pending(uuid, name, clock.instant().plus(ttl)));
        codeByPlayer.put(uuid, code);
        return code;
    }

    /** Uses up a code. Returns the player it belongs to, or empty if it is unknown or expired. */
    public synchronized Optional<Pending> consume(String code) {
        if (code == null) {
            return Optional.empty();
        }
        Pending pending = byCode.remove(code.trim());
        if (pending == null) {
            return Optional.empty();
        }
        codeByPlayer.remove(pending.uuid());
        if (!clock.instant().isBefore(pending.expiresAt())) {
            return Optional.empty();
        }
        return Optional.of(pending);
    }

    synchronized int size() {
        return byCode.size();
    }

    private void purgeExpired() {
        Instant now = clock.instant();
        byCode.entrySet().removeIf(entry -> {
            if (now.isBefore(entry.getValue().expiresAt())) {
                return false;
            }
            codeByPlayer.remove(entry.getValue().uuid());
            return true;
        });
    }
}
