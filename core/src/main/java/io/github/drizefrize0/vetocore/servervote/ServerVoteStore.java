package io.github.drizefrize0.vetocore.servervote;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Saves every server-list vote in votes.db. A vote made while the player is offline is kept as
 * "not delivered" and rewarded the next time they join.
 */
public final class ServerVoteStore implements AutoCloseable {

    /** One player's vote count, for the top voters list. */
    public record Count(String name, int votes) {
    }

    private final Connection connection;

    public ServerVoteStore(Path file) throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite driver not found", e);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS votes (
                        id         INTEGER PRIMARY KEY AUTOINCREMENT,
                        uuid       TEXT    NOT NULL,
                        name       TEXT    NOT NULL,
                        service    TEXT    NOT NULL,
                        created_at INTEGER NOT NULL,
                        delivered  INTEGER NOT NULL DEFAULT 0
                    )""");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS votes_uuid ON votes (uuid, service, created_at)");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS votes_time ON votes (created_at)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)");
        }
    }

    public synchronized long add(UUID uuid, String name, String service, Instant at, boolean delivered) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO votes (uuid, name, service, created_at, delivered) VALUES (?, ?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, uuid.toString());
            statement.setString(2, name);
            statement.setString(3, service);
            statement.setLong(4, at.toEpochMilli());
            statement.setInt(5, delivered ? 1 : 0);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1;
            }
        }
    }

    /** When this player last voted on this site, or null if never. */
    public synchronized Instant last(UUID uuid, String service) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT MAX(created_at) FROM votes WHERE uuid = ? AND service = ?")) {
            statement.setString(1, uuid.toString());
            statement.setString(2, service);
            try (ResultSet rows = statement.executeQuery()) {
                if (rows.next()) {
                    long value = rows.getLong(1);
                    return rows.wasNull() ? null : Instant.ofEpochMilli(value);
                }
                return null;
            }
        }
    }

    /**
     * Takes this player's undelivered votes and marks them delivered in one go, so two joins in a row
     * can't pay the same vote twice. Returns the sites they voted on, oldest first.
     */
    public synchronized List<String> takePending(UUID uuid) throws SQLException {
        List<String> services = new ArrayList<>();
        boolean auto = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT service FROM votes WHERE uuid = ? AND delivered = 0 ORDER BY created_at, id")) {
                statement.setString(1, uuid.toString());
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        services.add(rows.getString(1));
                    }
                }
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE votes SET delivered = 1 WHERE uuid = ? AND delivered = 0")) {
                statement.setString(1, uuid.toString());
                statement.executeUpdate();
            }
            connection.commit();
        } catch (SQLException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(auto);
        }
        return services;
    }

    /** How many votes this player made in [from, to). */
    public synchronized int count(UUID uuid, Instant from, Instant to) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM votes WHERE uuid = ? AND created_at >= ? AND created_at < ?")) {
            statement.setString(1, uuid.toString());
            statement.setLong(2, from.toEpochMilli());
            statement.setLong(3, to.toEpochMilli());
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? rows.getInt(1) : 0;
            }
        }
    }

    /** Most votes in [from, to), most first. Ties go to whoever reached the count first. Shows each player's latest name. */
    public synchronized List<Count> top(Instant from, Instant to, int limit) throws SQLException {
        List<Count> result = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT (SELECT v2.name FROM votes v2 WHERE v2.uuid = v.uuid ORDER BY v2.created_at DESC, v2.id DESC LIMIT 1),
                       COUNT(*) AS n, MAX(created_at) AS last
                FROM votes v
                WHERE created_at >= ? AND created_at < ?
                GROUP BY uuid
                ORDER BY n DESC, last ASC
                LIMIT ?""")) {
            statement.setLong(1, from.toEpochMilli());
            statement.setLong(2, to.toEpochMilli());
            statement.setInt(3, Math.max(1, limit));
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    result.add(new Count(rows.getString(1), rows.getInt(2)));
                }
            }
        }
        return result;
    }

    public synchronized String meta(String key) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT value FROM meta WHERE key = ?")) {
            statement.setString(1, key);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? rows.getString(1) : null;
            }
        }
    }

    public synchronized void setMeta(String key, String value) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO meta (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value")) {
            statement.setString(1, key);
            statement.setString(2, value);
            statement.executeUpdate();
        }
    }

    @Override
    public synchronized void close() throws SQLException {
        connection.close();
    }
}
