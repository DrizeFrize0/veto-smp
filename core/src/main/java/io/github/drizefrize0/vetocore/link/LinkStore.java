package io.github.drizefrize0.vetocore.link;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;
import java.util.UUID;

/**
 * Saved Minecraft to Discord links, in a small SQLite file.
 * One Minecraft account per Discord account and the other way round.
 */
public final class LinkStore implements AutoCloseable {

    public record Link(UUID uuid, String name, String discordId, long linkedAt) {
    }

    public enum SaveResult { SAVED, DISCORD_TAKEN }

    private final Connection connection;

    public LinkStore(Path file) throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite driver not found", e);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS links (
                        uuid       TEXT    PRIMARY KEY,
                        name       TEXT    NOT NULL,
                        discord_id TEXT    NOT NULL UNIQUE,
                        linked_at  INTEGER NOT NULL
                    )""");
            // One link reward per Minecraft account and per Discord account, ever (unlink + relink pays nothing).
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS link_rewards (
                        uuid       TEXT PRIMARY KEY,
                        discord_id TEXT NOT NULL UNIQUE
                    )""");
        }
    }

    /** Saves a link. Relinking the same Minecraft account to a new Discord account replaces the old one. */
    public synchronized SaveResult save(Link link) throws SQLException {
        Optional<Link> owner = findByDiscord(link.discordId());
        if (owner.isPresent() && !owner.get().uuid().equals(link.uuid())) {
            return SaveResult.DISCORD_TAKEN;
        }
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO links (uuid, name, discord_id, linked_at) VALUES (?, ?, ?, ?)
                ON CONFLICT(uuid) DO UPDATE SET
                    name = excluded.name, discord_id = excluded.discord_id, linked_at = excluded.linked_at""")) {
            statement.setString(1, link.uuid().toString());
            statement.setString(2, link.name());
            statement.setString(3, link.discordId());
            statement.setLong(4, link.linkedAt());
            statement.executeUpdate();
        }
        return SaveResult.SAVED;
    }

    public synchronized Optional<Link> findByUuid(UUID uuid) throws SQLException {
        return findOne("SELECT * FROM links WHERE uuid = ?", uuid.toString());
    }

    public synchronized Optional<Link> findByDiscord(String discordId) throws SQLException {
        return findOne("SELECT * FROM links WHERE discord_id = ?", discordId);
    }

    public synchronized Optional<Link> deleteByUuid(UUID uuid) throws SQLException {
        Optional<Link> link = findByUuid(uuid);
        if (link.isPresent()) {
            delete(link.get());
        }
        return link;
    }

    public synchronized Optional<Link> deleteByDiscord(String discordId) throws SQLException {
        Optional<Link> link = findByDiscord(discordId);
        if (link.isPresent()) {
            delete(link.get());
        }
        return link;
    }

    /** True the first time this Minecraft account and this Discord account earn the link reward; false after. */
    public synchronized boolean claimReward(UUID uuid, String discordId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT OR IGNORE INTO link_rewards (uuid, discord_id) VALUES (?, ?)")) {
            statement.setString(1, uuid.toString());
            statement.setString(2, discordId);
            return statement.executeUpdate() == 1;
        }
    }

    @Override
    public synchronized void close() throws SQLException {
        connection.close();
    }

    private void delete(Link link) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("DELETE FROM links WHERE uuid = ?")) {
            statement.setString(1, link.uuid().toString());
            statement.executeUpdate();
        }
    }

    private Optional<Link> findOne(String sql, String value) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, value);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) {
                    return Optional.empty();
                }
                return Optional.of(new Link(
                        UUID.fromString(row.getString("uuid")),
                        row.getString("name"),
                        row.getString("discord_id"),
                        row.getLong("linked_at")));
            }
        }
    }
}
