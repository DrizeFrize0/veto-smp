package io.github.drizefrize0.vetocore.crates;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Crate keys are just numbers in a table, not items, so they can't be duplicated or traded. */
public final class CrateStore implements AutoCloseable {

    private final Connection connection;

    public CrateStore(Path file) throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite driver not found", e);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement s = connection.createStatement()) {
            s.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS crate_keys (
                        uuid  TEXT    NOT NULL,
                        crate TEXT    NOT NULL,
                        count INTEGER NOT NULL CHECK (count >= 0),
                        PRIMARY KEY (uuid, crate)
                    )""");
        }
    }

    public synchronized void give(UUID uuid, String crate, int amount) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("""
                INSERT INTO crate_keys (uuid, crate, count) VALUES (?, ?, ?)
                ON CONFLICT(uuid, crate) DO UPDATE SET count = count + excluded.count""")) {
            s.setString(1, uuid.toString());
            s.setString(2, crate);
            s.setInt(3, amount);
            s.executeUpdate();
        }
    }

    /** Uses one key. False if they have none. */
    public synchronized boolean take(UUID uuid, String crate) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement(
                "UPDATE crate_keys SET count = count - 1 WHERE uuid = ? AND crate = ? AND count > 0")) {
            s.setString(1, uuid.toString());
            s.setString(2, crate);
            return s.executeUpdate() == 1;
        }
    }

    public synchronized Map<String, Integer> keys(UUID uuid) throws SQLException {
        Map<String, Integer> out = new HashMap<>();
        try (PreparedStatement s = connection.prepareStatement("SELECT crate, count FROM crate_keys WHERE uuid = ?")) {
            s.setString(1, uuid.toString());
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) {
                    out.put(r.getString(1), r.getInt(2));
                }
            }
        }
        return out;
    }

    @Override
    public synchronized void close() throws SQLException {
        connection.close();
    }
}
