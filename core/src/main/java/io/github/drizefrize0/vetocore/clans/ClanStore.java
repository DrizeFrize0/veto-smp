package io.github.drizefrize0.vetocore.clans;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Clans, their members and homes (clans.db). Season data: wipe.sh archives it. */
public final class ClanStore implements AutoCloseable {

    public record Clan(String tag, String name, UUID leader, long created, String home) {
    }

    public record Member(UUID uuid, String name, String tag) {
    }

    private final Connection connection;

    public ClanStore(Path file) throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite driver not found", e);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement s = connection.createStatement()) {
            s.executeUpdate("PRAGMA foreign_keys = ON");
            s.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS clans (
                        tag     TEXT PRIMARY KEY,
                        name    TEXT NOT NULL UNIQUE COLLATE NOCASE,
                        leader  TEXT NOT NULL,
                        created INTEGER NOT NULL,
                        home    TEXT
                    )""");
            s.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS members (
                        uuid TEXT PRIMARY KEY,
                        name TEXT NOT NULL,
                        tag  TEXT NOT NULL REFERENCES clans(tag) ON DELETE CASCADE
                    )""");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS members_tag ON members(tag)");
        }
    }

    /** Creates the clan with its leader as the first member. False if the tag or name is taken. */
    public synchronized boolean create(String tag, String name, UUID leader, String leaderName, long now) throws SQLException {
        connection.setAutoCommit(false);
        try (PreparedStatement c = connection.prepareStatement("INSERT INTO clans (tag, name, leader, created) VALUES (?, ?, ?, ?)");
             PreparedStatement m = connection.prepareStatement("INSERT INTO members (uuid, name, tag) VALUES (?, ?, ?)")) {
            c.setString(1, tag);
            c.setString(2, name);
            c.setString(3, leader.toString());
            c.setLong(4, now);
            c.executeUpdate();
            m.setString(1, leader.toString());
            m.setString(2, leaderName);
            m.setString(3, tag);
            m.executeUpdate();
            connection.commit();
            return true;
        } catch (SQLException e) {
            connection.rollback();
            if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) {
                return false;
            }
            throw e;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    public synchronized Clan clan(String tag) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("SELECT tag, name, leader, created, home FROM clans WHERE tag = ?")) {
            s.setString(1, tag);
            try (ResultSet r = s.executeQuery()) {
                return r.next() ? new Clan(r.getString(1), r.getString(2), UUID.fromString(r.getString(3)), r.getLong(4), r.getString(5)) : null;
            }
        }
    }

    public synchronized List<Clan> all() throws SQLException {
        List<Clan> out = new ArrayList<>();
        try (Statement s = connection.createStatement();
             ResultSet r = s.executeQuery("SELECT tag, name, leader, created, home FROM clans ORDER BY tag")) {
            while (r.next()) {
                out.add(new Clan(r.getString(1), r.getString(2), UUID.fromString(r.getString(3)), r.getLong(4), r.getString(5)));
            }
        }
        return out;
    }

    /** Every member's clan tag, for the in-memory lookup used by chat, damage and placeholders. */
    public synchronized Map<UUID, String> memberships() throws SQLException {
        Map<UUID, String> out = new HashMap<>();
        try (Statement s = connection.createStatement(); ResultSet r = s.executeQuery("SELECT uuid, tag FROM members")) {
            while (r.next()) {
                out.put(UUID.fromString(r.getString(1)), r.getString(2));
            }
        }
        return out;
    }

    public synchronized List<Member> members(String tag) throws SQLException {
        List<Member> out = new ArrayList<>();
        try (PreparedStatement s = connection.prepareStatement("SELECT uuid, name, tag FROM members WHERE tag = ? ORDER BY name")) {
            s.setString(1, tag);
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) {
                    out.add(new Member(UUID.fromString(r.getString(1)), r.getString(2), r.getString(3)));
                }
            }
        }
        return out;
    }

    /** Adds a member unless they're already in a clan (the primary key stops two clans at once). */
    public synchronized boolean join(String tag, UUID uuid, String name) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("INSERT OR IGNORE INTO members (uuid, name, tag) VALUES (?, ?, ?)")) {
            s.setString(1, uuid.toString());
            s.setString(2, name);
            s.setString(3, tag);
            return s.executeUpdate() == 1;
        }
    }

    public synchronized void leave(UUID uuid) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("DELETE FROM members WHERE uuid = ?")) {
            s.setString(1, uuid.toString());
            s.executeUpdate();
        }
    }

    public synchronized void disband(String tag) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("DELETE FROM clans WHERE tag = ?")) {
            s.setString(1, tag);
            s.executeUpdate();
        }
    }

    public synchronized void setLeader(String tag, UUID leader) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("UPDATE clans SET leader = ? WHERE tag = ?")) {
            s.setString(1, leader.toString());
            s.setString(2, tag);
            s.executeUpdate();
        }
    }

    /** home = "world,x,y,z,yaw,pitch". */
    public synchronized void setHome(String tag, String home) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("UPDATE clans SET home = ? WHERE tag = ?")) {
            s.setString(1, home);
            s.setString(2, tag);
            s.executeUpdate();
        }
    }

    @Override
    public synchronized void close() throws SQLException {
        connection.close();
    }
}
