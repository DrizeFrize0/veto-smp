package io.github.drizefrize0.vetocore.warn;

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

/** Saves warnings in warns.db. Old warnings stay for history but only recent ones count. */
public final class WarnStore implements AutoCloseable {

    /** One warning. {@code seen} is false until the player has been shown it. */
    public record Warning(long id, UUID uuid, String name, String reason, String staff, Instant at, boolean seen) {
    }

    private final Connection connection;

    public WarnStore(Path file) throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite driver not found", e);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS warns (
                        id         INTEGER PRIMARY KEY AUTOINCREMENT,
                        uuid       TEXT    NOT NULL,
                        name       TEXT    NOT NULL,
                        reason     TEXT    NOT NULL,
                        staff      TEXT    NOT NULL,
                        created_at INTEGER NOT NULL,
                        seen       INTEGER NOT NULL DEFAULT 0
                    )""");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS warns_uuid ON warns (uuid, created_at)");
        }
    }

    /** Adds a warning and returns its id. */
    public synchronized long add(UUID uuid, String name, String reason, String staff, Instant at, boolean seen)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO warns (uuid, name, reason, staff, created_at, seen) VALUES (?, ?, ?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, uuid.toString());
            statement.setString(2, name);
            statement.setString(3, reason);
            statement.setString(4, staff);
            statement.setLong(5, at.toEpochMilli());
            statement.setInt(6, seen ? 1 : 0);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1;
            }
        }
    }

    /** Warnings for a player since a time, newest first. */
    public synchronized List<Warning> since(UUID uuid, Instant from) throws SQLException {
        return query("SELECT * FROM warns WHERE uuid = ? AND created_at >= ? ORDER BY created_at DESC, id DESC",
                uuid.toString(), from.toEpochMilli());
    }

    /** Warnings the player hasn't been shown yet (given while they were offline). */
    public synchronized List<Warning> unseen(UUID uuid) throws SQLException {
        return query("SELECT * FROM warns WHERE uuid = ? AND seen = 0 ORDER BY created_at", uuid.toString());
    }

    public synchronized void markSeen(UUID uuid) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("UPDATE warns SET seen = 1 WHERE uuid = ?")) {
            statement.setString(1, uuid.toString());
            statement.executeUpdate();
        }
    }

    /** Deletes one warning. Returns false if there was no warning with that id. */
    public synchronized boolean remove(long id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("DELETE FROM warns WHERE id = ?")) {
            statement.setLong(1, id);
            return statement.executeUpdate() == 1;
        }
    }

    private List<Warning> query(String sql, Object... args) throws SQLException {
        List<Warning> list = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                statement.setObject(i + 1, args[i]);
            }
            try (ResultSet row = statement.executeQuery()) {
                while (row.next()) {
                    list.add(new Warning(row.getLong("id"), UUID.fromString(row.getString("uuid")), row.getString("name"),
                            row.getString("reason"), row.getString("staff"),
                            Instant.ofEpochMilli(row.getLong("created_at")), row.getInt("seen") == 1));
                }
            }
        }
        return list;
    }

    @Override
    public synchronized void close() throws SQLException {
        connection.close();
    }
}
