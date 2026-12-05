package io.github.drizefrize0.vetocore.bounty;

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

/** Bounties: one row per contribution. Claiming deletes the target's rows and returns the total. */
public final class BountyStore implements AutoCloseable {

    public record Total(UUID target, String name, long amount) {
    }

    private final Connection connection;

    public BountyStore(Path file) throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite driver not found", e);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement s = connection.createStatement()) {
            s.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS bounties (
                        id          INTEGER PRIMARY KEY AUTOINCREMENT,
                        target      TEXT    NOT NULL,
                        target_name TEXT    NOT NULL,
                        setter      TEXT    NOT NULL,
                        amount      INTEGER NOT NULL CHECK (amount > 0),
                        created_at  INTEGER NOT NULL
                    )""");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS bounties_target ON bounties (target)");
        }
    }

    public synchronized void add(UUID target, String targetName, UUID setter, long amount, Instant when) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement(
                "INSERT INTO bounties (target, target_name, setter, amount, created_at) VALUES (?, ?, ?, ?, ?)")) {
            s.setString(1, target.toString());
            s.setString(2, targetName);
            s.setString(3, setter.toString());
            s.setLong(4, amount);
            s.setLong(5, when.toEpochMilli());
            s.executeUpdate();
        }
    }

    public synchronized long total(UUID target) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("SELECT COALESCE(SUM(amount), 0) FROM bounties WHERE target = ?")) {
            s.setString(1, target.toString());
            try (ResultSet row = s.executeQuery()) {
                return row.next() ? row.getLong(1) : 0;
            }
        }
    }

    /** Removes every bounty on the target and returns the sum, in one transaction so it pays once. */
    public synchronized long claim(UUID target) throws SQLException {
        connection.setAutoCommit(false);
        try {
            long sum = total(target);
            try (PreparedStatement s = connection.prepareStatement("DELETE FROM bounties WHERE target = ?")) {
                s.setString(1, target.toString());
                s.executeUpdate();
            }
            connection.commit();
            return sum;
        } catch (SQLException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    public synchronized List<Total> top(int limit) throws SQLException {
        List<Total> out = new ArrayList<>();
        try (PreparedStatement s = connection.prepareStatement("""
                SELECT target, MAX(target_name), SUM(amount) AS total FROM bounties
                GROUP BY target ORDER BY total DESC LIMIT ?""")) {
            s.setInt(1, limit);
            try (ResultSet rows = s.executeQuery()) {
                while (rows.next()) {
                    out.add(new Total(UUID.fromString(rows.getString(1)), rows.getString(2), rows.getLong(3)));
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
