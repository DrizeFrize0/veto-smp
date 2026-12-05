package io.github.drizefrize0.vetocore.quests;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Quest progress per player per period, and login streaks. */
public final class QuestStore implements AutoCloseable {

    public record Streak(LocalDate last, int days) {
    }

    private final Connection connection;

    public QuestStore(Path file) throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite driver not found", e);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement s = connection.createStatement()) {
            s.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS quest_progress (
                        uuid     TEXT    NOT NULL,
                        period   TEXT    NOT NULL,
                        quest    TEXT    NOT NULL,
                        progress INTEGER NOT NULL,
                        done     INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY (uuid, period, quest)
                    )""");
            s.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS streaks (
                        uuid TEXT PRIMARY KEY,
                        last TEXT NOT NULL,
                        days INTEGER NOT NULL
                    )""");
        }
    }

    /** quest id -> progress; done quests are stored as -1. */
    public synchronized Map<String, Integer> load(UUID uuid, String period) throws SQLException {
        Map<String, Integer> out = new HashMap<>();
        try (PreparedStatement s = connection.prepareStatement(
                "SELECT quest, progress, done FROM quest_progress WHERE uuid = ? AND period = ?")) {
            s.setString(1, uuid.toString());
            s.setString(2, period);
            try (ResultSet rows = s.executeQuery()) {
                while (rows.next()) {
                    out.put(rows.getString(1), rows.getInt(3) == 1 ? -1 : rows.getInt(2));
                }
            }
        }
        return out;
    }

    public synchronized void save(UUID uuid, String period, String quest, int progress) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("""
                INSERT INTO quest_progress (uuid, period, quest, progress) VALUES (?, ?, ?, ?)
                ON CONFLICT(uuid, period, quest) DO UPDATE SET progress = excluded.progress WHERE done = 0""")) {
            s.setString(1, uuid.toString());
            s.setString(2, period);
            s.setString(3, quest);
            s.setInt(4, progress);
            s.executeUpdate();
        }
    }

    /** Marks a quest done. Returns false if it already was, so the reward is only paid once. */
    public synchronized boolean complete(UUID uuid, String period, String quest, int amount) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("""
                INSERT INTO quest_progress (uuid, period, quest, progress, done) VALUES (?, ?, ?, ?, 1)
                ON CONFLICT(uuid, period, quest) DO UPDATE SET progress = excluded.progress, done = 1 WHERE done = 0""")) {
            s.setString(1, uuid.toString());
            s.setString(2, period);
            s.setString(3, quest);
            s.setInt(4, amount);
            return s.executeUpdate() == 1;
        }
    }

    public synchronized Streak streak(UUID uuid) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("SELECT last, days FROM streaks WHERE uuid = ?")) {
            s.setString(1, uuid.toString());
            try (ResultSet row = s.executeQuery()) {
                return row.next() ? new Streak(LocalDate.parse(row.getString(1)), row.getInt(2)) : null;
            }
        }
    }

    /** Saves today's streak. Returns false if today was already recorded (no second reward). */
    public synchronized boolean recordLogin(UUID uuid, LocalDate today, int days) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("""
                INSERT INTO streaks (uuid, last, days) VALUES (?, ?, ?)
                ON CONFLICT(uuid) DO UPDATE SET last = excluded.last, days = excluded.days WHERE last <> excluded.last""")) {
            s.setString(1, uuid.toString());
            s.setString(2, today.toString());
            s.setInt(3, days);
            return s.executeUpdate() == 1;
        }
    }

    @Override
    public synchronized void close() throws SQLException {
        connection.close();
    }
}
