package io.github.drizefrize0.vetocore.pvp;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;
import java.util.UUID;

/** Saves each player's PvP setting so it survives restarts. No row = the default from config. */
public final class PvpStore implements AutoCloseable {

    private final Connection connection;

    public PvpStore(Path file) throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite driver not found", e);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS pvp (
                        uuid    TEXT    PRIMARY KEY,
                        enabled INTEGER NOT NULL
                    )""");
        }
    }

    public synchronized Optional<Boolean> get(UUID uuid) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT enabled FROM pvp WHERE uuid = ?")) {
            statement.setString(1, uuid.toString());
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? Optional.of(row.getInt(1) == 1) : Optional.empty();
            }
        }
    }

    public synchronized void set(UUID uuid, boolean enabled) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO pvp (uuid, enabled) VALUES (?, ?) ON CONFLICT(uuid) DO UPDATE SET enabled = excluded.enabled")) {
            statement.setString(1, uuid.toString());
            statement.setInt(2, enabled ? 1 : 0);
            statement.executeUpdate();
        }
    }

    @Override
    public synchronized void close() throws SQLException {
        connection.close();
    }
}
