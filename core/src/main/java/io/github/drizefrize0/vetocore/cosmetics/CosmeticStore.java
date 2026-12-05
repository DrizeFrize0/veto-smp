package io.github.drizefrize0.vetocore.cosmetics;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Cosmetics each player owns and has switched on. Kept across season wipes (wipe.sh leaves
 * cosmetics.db alone): they were paid for, and they're not an advantage.
 */
public final class CosmeticStore implements AutoCloseable {

    private final Connection connection;

    public CosmeticStore(Path file) throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite driver not found", e);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement s = connection.createStatement()) {
            s.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS owned (
                        uuid      TEXT    NOT NULL,
                        kind      TEXT    NOT NULL,
                        id        TEXT    NOT NULL,
                        bought_at INTEGER NOT NULL,
                        PRIMARY KEY (uuid, kind, id)
                    )""");
            s.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS active (
                        uuid TEXT NOT NULL,
                        kind TEXT NOT NULL,
                        id   TEXT NOT NULL,
                        PRIMARY KEY (uuid, kind)
                    )""");
        }
    }

    public synchronized Set<String> owned(UUID player, CosmeticRules.Kind kind) throws SQLException {
        Set<String> out = new HashSet<>();
        try (PreparedStatement s = connection.prepareStatement("SELECT id FROM owned WHERE uuid = ? AND kind = ?")) {
            s.setString(1, player.toString());
            s.setString(2, kind.name());
            try (ResultSet rows = s.executeQuery()) {
                while (rows.next()) {
                    out.add(rows.getString(1));
                }
            }
        }
        return out;
    }

    /** True if this added it; false if they already had it (so the caller refunds). */
    public synchronized boolean add(UUID player, CosmeticRules.Kind kind, String id, long when) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement(
                "INSERT OR IGNORE INTO owned (uuid, kind, id, bought_at) VALUES (?, ?, ?, ?)")) {
            s.setString(1, player.toString());
            s.setString(2, kind.name());
            s.setString(3, id);
            s.setLong(4, when);
            return s.executeUpdate() == 1;
        }
    }

    /** kind -> id of what's switched on. */
    public synchronized Map<CosmeticRules.Kind, String> active(UUID player) throws SQLException {
        Map<CosmeticRules.Kind, String> out = new HashMap<>();
        try (PreparedStatement s = connection.prepareStatement("SELECT kind, id FROM active WHERE uuid = ?")) {
            s.setString(1, player.toString());
            try (ResultSet rows = s.executeQuery()) {
                while (rows.next()) {
                    try {
                        out.put(CosmeticRules.Kind.valueOf(rows.getString(1)), rows.getString(2));
                    } catch (IllegalArgumentException ignored) {
                        // a kind from a newer version
                    }
                }
            }
        }
        return out;
    }

    /** Switches one on (id) or off (null). */
    public synchronized void setActive(UUID player, CosmeticRules.Kind kind, String id) throws SQLException {
        String sql = id == null ? "DELETE FROM active WHERE uuid = ? AND kind = ?"
                : "INSERT INTO active (uuid, kind, id) VALUES (?, ?, ?) ON CONFLICT (uuid, kind) DO UPDATE SET id = excluded.id";
        try (PreparedStatement s = connection.prepareStatement(sql)) {
            s.setString(1, player.toString());
            s.setString(2, kind.name());
            if (id != null) {
                s.setString(3, id);
            }
            s.executeUpdate();
        }
    }

    @Override
    public synchronized void close() throws SQLException {
        connection.close();
    }
}
