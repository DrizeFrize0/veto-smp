package io.github.drizefrize0.vetocore.guard;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Remembers which accounts joined from which connection, to spot alt accounts.
 *
 * <p>IPs are never saved: each one is hashed with a secret salt first. Two accounts from the same
 * IP get the same hash, which is all we need, and a leaked database doesn't leak anyone's IP.
 */
public final class GuardStore implements AutoCloseable {

    /** An account seen on the server. */
    public record Account(UUID uuid, String name, Instant lastSeen) {
    }

    private final Connection connection;
    private final String salt;

    public GuardStore(Path file, String salt) throws SQLException {
        this.salt = salt;
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite driver not found", e);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS seen (
                        uuid      TEXT    NOT NULL,
                        name      TEXT    NOT NULL,
                        ip_hash   TEXT    NOT NULL,
                        last_seen INTEGER NOT NULL,
                        PRIMARY KEY (uuid, ip_hash)
                    )""");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS seen_ip ON seen (ip_hash)");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS seen_name ON seen (name COLLATE NOCASE)");
        }
    }

    /** Salted SHA-256 of an IP, as hex. */
    public String hash(String ip) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest((salt + "|" + ip).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Saves a login and returns the OTHER accounts that used the same IP, newest first. */
    public synchronized List<Account> record(UUID uuid, String name, String ip, Instant now) throws SQLException {
        String ipHash = hash(ip);
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO seen (uuid, name, ip_hash, last_seen) VALUES (?, ?, ?, ?)
                ON CONFLICT(uuid, ip_hash) DO UPDATE SET name = excluded.name, last_seen = excluded.last_seen""")) {
            statement.setString(1, uuid.toString());
            statement.setString(2, name);
            statement.setString(3, ipHash);
            statement.setLong(4, now.toEpochMilli());
            statement.executeUpdate();
        }
        // Keep names current on all rows, so /alts shows today's name.
        try (PreparedStatement statement = connection.prepareStatement("UPDATE seen SET name = ? WHERE uuid = ?")) {
            statement.setString(1, name);
            statement.setString(2, uuid.toString());
            statement.executeUpdate();
        }
        return query("""
                SELECT uuid, name, MAX(last_seen) FROM seen WHERE ip_hash = ? AND uuid <> ?
                GROUP BY uuid ORDER BY MAX(last_seen) DESC""", ipHash, uuid.toString());
    }

    /** Every other account that ever shared an IP with this one. */
    public synchronized List<Account> altsOf(UUID uuid) throws SQLException {
        return query("""
                SELECT s.uuid, s.name, MAX(s.last_seen) FROM seen s
                WHERE s.ip_hash IN (SELECT ip_hash FROM seen WHERE uuid = ?) AND s.uuid <> ?
                GROUP BY s.uuid ORDER BY MAX(s.last_seen) DESC""", uuid.toString(), uuid.toString());
    }

    /** Finds a player by their last known name (any case). */
    public synchronized Optional<UUID> findByName(String name) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT uuid FROM seen WHERE name = ? COLLATE NOCASE ORDER BY last_seen DESC LIMIT 1")) {
            statement.setString(1, name);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? Optional.of(UUID.fromString(row.getString(1))) : Optional.empty();
            }
        }
    }

    /** Deletes rows older than the cut-off. Returns how many went. */
    public synchronized int forgetBefore(Instant cutoff) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("DELETE FROM seen WHERE last_seen < ?")) {
            statement.setLong(1, cutoff.toEpochMilli());
            return statement.executeUpdate();
        }
    }

    private List<Account> query(String sql, String... args) throws SQLException {
        List<Account> accounts = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                statement.setString(i + 1, args[i]);
            }
            try (ResultSet row = statement.executeQuery()) {
                while (row.next()) {
                    accounts.add(new Account(UUID.fromString(row.getString(1)), row.getString(2),
                            Instant.ofEpochMilli(row.getLong(3))));
                }
            }
        }
        return accounts;
    }

    @Override
    public synchronized void close() throws SQLException {
        connection.close();
    }
}
