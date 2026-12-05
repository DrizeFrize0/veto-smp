package io.github.drizefrize0.vetocore.ranks;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Which playtime ranks each player has been given, so the reward commands run only once.
 * Kept across season wipes: a Legend stays a Legend.
 */
public final class RankStore implements AutoCloseable {

    private final Connection connection;

    public RankStore(Path file) throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite driver not found", e);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS ranks_given (
                        uuid     TEXT    NOT NULL,
                        rank     TEXT    NOT NULL,
                        given_at INTEGER NOT NULL,
                        PRIMARY KEY (uuid, rank)
                    )""");
        }
    }

    public synchronized Set<String> given(UUID uuid) throws SQLException {
        Set<String> out = new HashSet<>();
        try (PreparedStatement s = connection.prepareStatement("SELECT rank FROM ranks_given WHERE uuid = ?")) {
            s.setString(1, uuid.toString());
            try (ResultSet rows = s.executeQuery()) {
                while (rows.next()) {
                    out.add(rows.getString(1));
                }
            }
        }
        return out;
    }

    /** Records the rank. Returns false if it was already given (so the caller doesn't pay twice). */
    public synchronized boolean give(UUID uuid, String rank, Instant when) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement(
                "INSERT OR IGNORE INTO ranks_given (uuid, rank, given_at) VALUES (?, ?, ?)")) {
            s.setString(1, uuid.toString());
            s.setString(2, rank);
            s.setLong(3, when.toEpochMilli());
            return s.executeUpdate() == 1;
        }
    }

    @Override
    public synchronized void close() throws SQLException {
        connection.close();
    }
}
