package io.github.drizefrize0.vetocore.houses;

import java.time.Instant;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** A rented house as it is right now. Main thread only; HouseStore keeps the copy on disk. */
public final class Rental {

    final String house;
    final UUID owner;
    final String ownerName;
    Instant paidUntil;
    /** The rent is over and the house still has to be emptied (kept on disk, so a restart finishes the job). */
    boolean leaving;
    /** Room blocks that came with the house. They drop nothing, so nobody can rent, strip and rent again. */
    BitSet original;
    HouseType type = HouseType.HOME;
    /** uuid -> name */
    final Map<UUID, String> trusted = new LinkedHashMap<>();
    final Map<UUID, String> banned = new LinkedHashMap<>();

    Rental(String house, UUID owner, String ownerName, Instant paidUntil, boolean leaving, BitSet original) {
        this.house = house;
        this.owner = owner;
        this.ownerName = ownerName;
        this.paidUntil = paidUntil;
        this.leaving = leaving;
        this.original = original;
    }

    boolean canBuild(UUID player) {
        return !leaving && (owner.equals(player) || trusted.containsKey(player));
    }

    boolean isBanned(UUID player) {
        return !leaving && banned.containsKey(player);
    }
}
