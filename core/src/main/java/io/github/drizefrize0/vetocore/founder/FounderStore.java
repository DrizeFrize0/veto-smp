package io.github.drizefrize0.vetocore.founder;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.UUID;

/**
 * Remembers who earned the Founder tag, so it survives season resets and server moves.
 * Players are only ever added, never removed.
 */
public final class FounderStore implements AutoCloseable {

    private final Connection connection;

    public FounderStore(Path file) throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite driver not found", e);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS founders (
                        uuid       TEXT    PRIMARY KEY,
                        name       TEXT    NOT NULL,
                        granted_at INTEGER NOT NULL
                    )""");
        }
    }

    /** True if the player is already a founder. */
    public synchronized boolean isFounder(UUID uuid) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT 1 FROM founders WHERE uuid = ?")) {
            statement.setString(1, uuid.toString());
            try (ResultSet row = statement.executeQuery()) {
                return row.next();
            }
        }
    }

    /** Adds the player. Returns false if they were already a founder. */
    public synchronized boolean add(UUID uuid, String name, Instant when) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT OR IGNORE INTO founders (uuid, name, granted_at) VALUES (?, ?, ?)")) {
            statement.setString(1, uuid.toString());
            statement.setString(2, name);
            statement.setLong(3, when.toEpochMilli());
            return statement.executeUpdate() == 1;
        }
    }

    public synchronized int count() throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet row = statement.executeQuery("SELECT COUNT(*) FROM founders")) {
            return row.next() ? row.getInt(1) : 0;
        }
    }

    @Override
    public synchronized void close() throws SQLException {
        connection.close();
    }
}
