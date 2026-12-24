package io.github.drizefrize0.vetocore.houses;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * houses.db: who rents which spawn house, who they trust or banned, what the room looked like before, and the
 * things of past renters that wait for /house collect. Resets each season (wipe.sh archives it).
 */
public final class HouseStore implements AutoCloseable {

    public record Stored(long id, byte[] item) {
    }

    private final Connection connection;

    public HouseStore(Path file) throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite driver not found", e);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement s = connection.createStatement()) {
            s.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS rentals (
                        house      TEXT    PRIMARY KEY,
                        owner      TEXT    NOT NULL,
                        owner_name TEXT    NOT NULL,
                        paid_until INTEGER NOT NULL,
                        leaving    INTEGER NOT NULL DEFAULT 0 CHECK (leaving IN (0, 1)),
                        original   BLOB    NOT NULL,
                        type       TEXT    NOT NULL DEFAULT 'home'
                    )""");
            s.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS members (
                        house TEXT NOT NULL,
                        uuid  TEXT NOT NULL,
                        name  TEXT NOT NULL,
                        role  TEXT NOT NULL CHECK (role IN ('trusted', 'banned')),
                        PRIMARY KEY (house, uuid)
                    )""");
            // Kept after the renter leaves, so staff can still put a broken house back with /house reset.
            s.executeUpdate("CREATE TABLE IF NOT EXISTS snapshots (house TEXT PRIMARY KEY, data BLOB NOT NULL)");
            s.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS storage (
                        id    INTEGER PRIMARY KEY AUTOINCREMENT,
                        owner TEXT    NOT NULL,
                        item  BLOB    NOT NULL
                    )""");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS storage_owner ON storage (owner)");
        }
    }

    public synchronized Map<String, Rental> load() throws SQLException {
        Map<String, Rental> out = new LinkedHashMap<>();
        try (Statement s = connection.createStatement()) {
            try (ResultSet r = s.executeQuery("SELECT house, owner, owner_name, paid_until, leaving, original, type FROM rentals ORDER BY house")) {
                while (r.next()) {
                    Rental rental = new Rental(r.getString(1), UUID.fromString(r.getString(2)), r.getString(3),
                            Instant.ofEpochMilli(r.getLong(4)), r.getInt(5) == 1, BitSet.valueOf(r.getBytes(6)));
                    HouseType type = HouseType.of(r.getString(7));
                    rental.type = type == null ? HouseType.HOME : type;
                    out.put(rental.house, rental);
                }
            }
            try (ResultSet r = s.executeQuery("SELECT house, uuid, name, role FROM members ORDER BY rowid")) {
                while (r.next()) {
                    Rental rental = out.get(r.getString(1));
                    if (rental != null) {
                        (r.getString(4).equals("trusted") ? rental.trusted : rental.banned).put(UUID.fromString(r.getString(2)), r.getString(3));
                    }
                }
            }
        }
        return out;
    }

    /** False if someone already rents it (two people clicking at once). */
    public synchronized boolean rent(Rental rental, byte[] snapshot) throws SQLException {
        return transaction(() -> {
            try (PreparedStatement s = connection.prepareStatement(
                    "INSERT OR IGNORE INTO rentals (house, owner, owner_name, paid_until, original) VALUES (?, ?, ?, ?, ?)")) {
                s.setString(1, rental.house);
                s.setString(2, rental.owner.toString());
                s.setString(3, rental.ownerName);
                s.setLong(4, rental.paidUntil.toEpochMilli());
                s.setBytes(5, rental.original.toByteArray());
                if (s.executeUpdate() == 0) {
                    return false;
                }
            }
            update("DELETE FROM members WHERE house = ?", rental.house);
            update("INSERT OR REPLACE INTO snapshots (house, data) VALUES (?, ?)", rental.house, snapshot);
            return true;
        });
    }

    public synchronized void setPaidUntil(String house, Instant until) throws SQLException {
        update("UPDATE rentals SET paid_until = ? WHERE house = ?", until.toEpochMilli(), house);
    }

    public synchronized void setType(String house, HouseType type) throws SQLException {
        update("UPDATE rentals SET type = ? WHERE house = ?", type.id(), house);
    }

    public synchronized void setLeaving(String house) throws SQLException {
        update("UPDATE rentals SET leaving = 1 WHERE house = ?", house);
    }

    public synchronized void setOriginal(String house, BitSet original) throws SQLException {
        update("UPDATE rentals SET original = ? WHERE house = ?", original.toByteArray(), house);
    }

    /** role: trusted, banned, or null to forget them. */
    public synchronized void setRole(String house, UUID player, String name, String role) throws SQLException {
        if (role == null) {
            update("DELETE FROM members WHERE house = ? AND uuid = ?", house, player.toString());
        } else {
            update("INSERT OR REPLACE INTO members (house, uuid, name, role) VALUES (?, ?, ?, ?)", house, player.toString(), name, role);
        }
    }

    public synchronized byte[] snapshot(String house) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("SELECT data FROM snapshots WHERE house = ?")) {
            s.setString(1, house);
            try (ResultSet r = s.executeQuery()) {
                return r.next() ? r.getBytes(1) : null;
            }
        }
    }

    /** Ends a rental and stores the renter's things, both or neither. */
    public synchronized void finish(String house, UUID owner, List<byte[]> items) throws SQLException {
        transaction(() -> {
            for (byte[] item : items) {
                update("INSERT INTO storage (owner, item) VALUES (?, ?)", owner.toString(), item);
            }
            update("DELETE FROM members WHERE house = ?", house);
            update("DELETE FROM rentals WHERE house = ?", house);
            return true;
        });
    }

    public synchronized void store(UUID owner, byte[] item) throws SQLException {
        update("INSERT INTO storage (owner, item) VALUES (?, ?)", owner.toString(), item);
    }

    public synchronized int storedCount(UUID owner) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("SELECT COUNT(*) FROM storage WHERE owner = ?")) {
            s.setString(1, owner.toString());
            try (ResultSet r = s.executeQuery()) {
                return r.next() ? r.getInt(1) : 0;
            }
        }
    }

    public synchronized List<Stored> stored(UUID owner, int limit) throws SQLException {
        List<Stored> out = new ArrayList<>();
        try (PreparedStatement s = connection.prepareStatement("SELECT id, item FROM storage WHERE owner = ? ORDER BY id LIMIT ?")) {
            s.setString(1, owner.toString());
            s.setInt(2, limit);
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) {
                    out.add(new Stored(r.getLong(1), r.getBytes(2)));
                }
            }
        }
        return out;
    }

    /** Takes one stack out of storage. False if it was already gone, so it can never be handed out twice. */
    public synchronized boolean takeStored(long id) throws SQLException {
        return update("DELETE FROM storage WHERE id = ?", id) == 1;
    }

    private int update(String sql, Object... values) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                s.setObject(i + 1, values[i]);
            }
            return s.executeUpdate();
        }
    }

    private interface Work {
        boolean run() throws SQLException;
    }

    private boolean transaction(Work work) throws SQLException {
        connection.setAutoCommit(false);
        try {
            boolean result = work.run();
            connection.commit();
            return result;
        } catch (SQLException | RuntimeException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    @Override
    public synchronized void close() throws SQLException {
        connection.close();
    }
}
