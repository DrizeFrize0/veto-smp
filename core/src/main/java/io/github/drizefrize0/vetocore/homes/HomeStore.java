package io.github.drizefrize0.vetocore.homes;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

/** How many extra homes each player bought this season, and which vh tier VetoCore last gave them. */
public final class HomeStore implements AutoCloseable {

    public record Row(int bought, int applied) {
    }

    private final Connection connection;

    public HomeStore(Path file) throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite driver not found", e);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement s = connection.createStatement()) {
            s.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS extra_homes (
                        uuid    TEXT    PRIMARY KEY,
                        bought  INTEGER NOT NULL DEFAULT 0 CHECK (bought >= 0),
                        applied INTEGER NOT NULL DEFAULT 0
                    )""");
        }
    }

    /** The player's row, or null the first time this season. */
    public synchronized Row get(UUID player) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("SELECT bought, applied FROM extra_homes WHERE uuid = ?")) {
            s.setString(1, player.toString());
            try (ResultSet row = s.executeQuery()) {
                return row.next() ? new Row(row.getInt(1), row.getInt(2)) : null;
            }
        }
    }

    public synchronized void ensure(UUID player) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("INSERT OR IGNORE INTO extra_homes (uuid) VALUES (?)")) {
            s.setString(1, player.toString());
            s.executeUpdate();
        }
    }

    /** Adds one home only if they still have {@code expected}, so a double click can't buy two for one price. */
    public synchronized boolean buy(UUID player, int expected) throws SQLException {
        ensure(player);
        try (PreparedStatement s = connection.prepareStatement(
                "UPDATE extra_homes SET bought = bought + 1 WHERE uuid = ? AND bought = ?")) {
            s.setString(1, player.toString());
            s.setInt(2, expected);
            return s.executeUpdate() == 1;
        }
    }

    public synchronized void setApplied(UUID player, int tier) throws SQLException {
        ensure(player);
        try (PreparedStatement s = connection.prepareStatement("UPDATE extra_homes SET applied = ? WHERE uuid = ?")) {
            s.setInt(1, tier);
            s.setString(2, player.toString());
            s.executeUpdate();
        }
    }

    @Override
    public synchronized void close() throws SQLException {
        connection.close();
    }
}
