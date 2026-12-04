package io.github.drizefrize0.vetocore.pvp;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The PvP toggle and combat tag rules, with no Minecraft code so they can be unit tested.
 *
 * <p>A hit between two players only counts if BOTH have PvP on. A counted hit tags both players for
 * {@code tagTime}. While tagged you can't turn PvP off or teleport away, and logging out kills you.
 */
public final class PvpRules {

    /** Why a hit was allowed or blocked. */
    public enum Verdict { ALLOWED, ATTACKER_OFF, VICTIM_OFF }

    /** Result of trying to change your PvP setting. */
    public enum ToggleResult { CHANGED, UNCHANGED, COOLDOWN, IN_COMBAT }

    private final Map<UUID, Boolean> enabled = new ConcurrentHashMap<>();
    private final Map<UUID, Instant> lastToggle = new ConcurrentHashMap<>();
    private final Map<UUID, Instant> taggedUntil = new ConcurrentHashMap<>();
    private final boolean defaultOn;
    private final Duration cooldown;
    private final Duration tagTime;

    public PvpRules(boolean defaultOn, Duration cooldown, Duration tagTime) {
        this.defaultOn = defaultOn;
        this.cooldown = cooldown;
        this.tagTime = tagTime;
    }

    /** Loads a saved setting (from the database) without touching the cooldown. */
    public void load(UUID player, boolean on) {
        enabled.put(player, on);
    }

    /** Forgets a player who left, except their combat tag (that's handled on quit). */
    public void unload(UUID player) {
        enabled.remove(player);
        lastToggle.remove(player);
        taggedUntil.remove(player);
    }

    public boolean isOn(UUID player) {
        return enabled.getOrDefault(player, defaultOn);
    }

    public Verdict check(UUID attacker, UUID victim) {
        if (!isOn(attacker)) {
            return Verdict.ATTACKER_OFF;
        }
        if (!isOn(victim)) {
            return Verdict.VICTIM_OFF;
        }
        return Verdict.ALLOWED;
    }

    /** Tags both players after a counted hit. */
    public void tag(UUID attacker, UUID victim, Instant now) {
        Instant until = now.plus(tagTime);
        taggedUntil.put(attacker, until);
        taggedUntil.put(victim, until);
    }

    public boolean isTagged(UUID player, Instant now) {
        Instant until = taggedUntil.get(player);
        return until != null && now.isBefore(until);
    }

    /** Seconds of combat tag left, rounded up. 0 when not tagged. */
    public long tagSecondsLeft(UUID player, Instant now) {
        Instant until = taggedUntil.get(player);
        if (until == null || !now.isBefore(until)) {
            return 0;
        }
        return (Duration.between(now, until).toMillis() + 999) / 1000;
    }

    public void untag(UUID player) {
        taggedUntil.remove(player);
    }

    /** Seconds until this player may toggle again. 0 = now. */
    public long cooldownSecondsLeft(UUID player, Instant now) {
        Instant last = lastToggle.get(player);
        if (last == null) {
            return 0;
        }
        Instant ready = last.plus(cooldown);
        return now.isBefore(ready) ? (Duration.between(now, ready).toMillis() + 999) / 1000 : 0;
    }

    /**
     * Sets PvP on or off. Turning it ON is always allowed straight away (you're only making yourself
     * a target). Turning it OFF is blocked in combat and during the cooldown, so nobody hides mid-fight.
     */
    public ToggleResult set(UUID player, boolean on, Instant now) {
        if (isOn(player) == on) {
            return ToggleResult.UNCHANGED;
        }
        if (!on) {
            if (isTagged(player, now)) {
                return ToggleResult.IN_COMBAT;
            }
            if (cooldownSecondsLeft(player, now) > 0) {
                return ToggleResult.COOLDOWN;
            }
        }
        enabled.put(player, on);
        lastToggle.put(player, now);
        return ToggleResult.CHANGED;
    }

    /** True if a command (without the slash) is one that's blocked in combat, like "home" or "tpa". */
    public static boolean isBlockedCommand(String message, Iterable<String> blocked) {
        String text = message.startsWith("/") ? message.substring(1) : message;
        String label = text.split(" ", 2)[0].toLowerCase(java.util.Locale.ROOT);
        int colon = label.indexOf(':');
        if (colon >= 0) {
            label = label.substring(colon + 1); // essentials:home -> home
        }
        for (String command : blocked) {
            if (label.equals(command.toLowerCase(java.util.Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }
}
