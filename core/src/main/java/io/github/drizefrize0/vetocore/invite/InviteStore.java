package io.github.drizefrize0.vetocore.invite;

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
import java.util.Optional;
import java.util.UUID;

/**
 * Who invited whom (invites.db). Each player can be invited once. The invite pays out when the new
 * player has played long enough: the new player is paid straight away (they're online), the inviter
 * gets milestone rewards (1, 3, 5 friends) when they're next online. Also remembers who won each race.
 */
public final class InviteStore implements AutoCloseable {

    public record Invite(UUID invitee, String inviteeName, UUID inviter, String inviterName, Instant createdAt,
                         Instant rewardedAt, boolean inviterPaid, boolean blocked) {
    }

    private final Connection connection;

    public InviteStore(Path file) throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite driver not found", e);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS invites (
                        invitee      TEXT    PRIMARY KEY,
                        invitee_name TEXT    NOT NULL,
                        inviter      TEXT    NOT NULL,
                        inviter_name TEXT    NOT NULL,
                        created_at   INTEGER NOT NULL,
                        rewarded_at  INTEGER,
                        inviter_paid INTEGER NOT NULL DEFAULT 0
                    )""");
            if (!hasColumn(statement, "blocked")) { // added in 0.19
                statement.executeUpdate("ALTER TABLE invites ADD COLUMN blocked INTEGER NOT NULL DEFAULT 0");
            }
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS invite_milestones (
                        inviter TEXT    NOT NULL,
                        invites INTEGER NOT NULL,
                        PRIMARY KEY (inviter, invites)
                    )""");
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS invite_races (
                        race    TEXT    PRIMARY KEY,
                        uuid    TEXT    NOT NULL,
                        name    TEXT    NOT NULL,
                        invites INTEGER NOT NULL,
                        won_at  INTEGER NOT NULL
                    )""");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS invites_inviter ON invites (inviter)");
        }
    }

    private static boolean hasColumn(Statement statement, String column) throws SQLException {
        try (ResultSet rows = statement.executeQuery("PRAGMA table_info(invites)")) {
            while (rows.next()) {
                if (column.equals(rows.getString("name"))) {
                    return true;
                }
            }
            return false;
        }
    }

    /** Saves an invite. False if this player was already invited by someone. */
    public synchronized boolean add(UUID invitee, String inviteeName, UUID inviter, String inviterName, Instant at)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT OR IGNORE INTO invites (invitee, invitee_name, inviter, inviter_name, created_at) VALUES (?, ?, ?, ?, ?)")) {
            statement.setString(1, invitee.toString());
            statement.setString(2, inviteeName);
            statement.setString(3, inviter.toString());
            statement.setString(4, inviterName);
            statement.setLong(5, at.toEpochMilli());
            return statement.executeUpdate() == 1;
        }
    }

    public synchronized Optional<Invite> of(UUID invitee) throws SQLException {
        List<Invite> rows = query("SELECT * FROM invites WHERE invitee = ?", invitee.toString());
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    /** Marks the invite as paid out. False if it already was, so it can never pay twice. */
    public synchronized boolean markRewarded(UUID invitee, Instant at) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE invites SET rewarded_at = ? WHERE invitee = ? AND rewarded_at IS NULL AND blocked = 0")) {
            statement.setLong(1, at.toEpochMilli());
            statement.setString(2, invitee.toString());
            return statement.executeUpdate() == 1;
        }
    }

    /** This invite never counts: the two accounts turned out to share a home network. */
    public synchronized void block(UUID invitee) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE invites SET blocked = 1 WHERE invitee = ? AND rewarded_at IS NULL")) {
            statement.setString(1, invitee.toString());
            statement.executeUpdate();
        }
    }

    /** Milestones this inviter has reached but not been paid for. Marks them paid, so each pays once. */
    public synchronized List<InviteRules.Milestone> takeMilestones(UUID inviter, List<InviteRules.Milestone> milestones)
            throws SQLException {
        int count = rewardedCount(inviter);
        List<InviteRules.Milestone> due = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT OR IGNORE INTO invite_milestones (inviter, invites) VALUES (?, ?)")) {
            for (InviteRules.Milestone milestone : milestones) {
                if (milestone.invites() > count) {
                    continue;
                }
                statement.setString(1, inviter.toString());
                statement.setInt(2, milestone.invites());
                if (statement.executeUpdate() == 1) {
                    due.add(milestone);
                }
            }
        }
        return due;
    }

    /** Most counted invites that finished in [from, to). On a tie, whoever got there first is ahead. */
    public synchronized List<InviteRules.Standing> standings(Instant from, Instant to, int limit) throws SQLException {
        List<InviteRules.Standing> result = new ArrayList<>();
        // SQLite takes inviter_name from the row that MAX(rewarded_at) came from, so it's the newest name.
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT inviter, inviter_name, COUNT(*) AS n, MAX(rewarded_at) AS last FROM invites
                WHERE rewarded_at >= ? AND rewarded_at < ? GROUP BY inviter
                ORDER BY n DESC, last ASC, inviter LIMIT ?""")) {
            statement.setLong(1, from.toEpochMilli());
            statement.setLong(2, to.toEpochMilli());
            statement.setInt(3, limit);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    result.add(new InviteRules.Standing(UUID.fromString(rows.getString("inviter")),
                            rows.getString("inviter_name"), rows.getInt("n")));
                }
            }
        }
        return result;
    }

    /** Saves the winner of a race. False if that race already has one, so the prize is given once. */
    public synchronized boolean recordWinner(String race, InviteRules.Standing winner, Instant at) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT OR IGNORE INTO invite_races (race, uuid, name, invites, won_at) VALUES (?, ?, ?, ?, ?)")) {
            statement.setString(1, race);
            statement.setString(2, winner.uuid().toString());
            statement.setString(3, winner.name());
            statement.setInt(4, winner.invites());
            statement.setLong(5, at.toEpochMilli());
            return statement.executeUpdate() == 1;
        }
    }

    public synchronized Optional<InviteRules.Standing> winnerOf(String race) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT uuid, name, invites FROM invite_races WHERE race = ?")) {
            statement.setString(1, race);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? Optional.of(new InviteRules.Standing(UUID.fromString(row.getString("uuid")),
                        row.getString("name"), row.getInt("invites"))) : Optional.empty();
            }
        }
    }

    /** Takes the inviter's finished-but-unpaid invites and marks them paid. Returns the new players' names. */
    public synchronized List<String> takeInviterRewards(UUID inviter) throws SQLException {
        List<Invite> rows = query(
                "SELECT * FROM invites WHERE inviter = ? AND rewarded_at IS NOT NULL AND inviter_paid = 0 ORDER BY rewarded_at",
                inviter.toString());
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE invites SET inviter_paid = 1 WHERE inviter = ? AND rewarded_at IS NOT NULL AND inviter_paid = 0")) {
            statement.setString(1, inviter.toString());
            statement.executeUpdate();
        }
        return rows.stream().map(Invite::inviteeName).toList();
    }

    /** How many of this player's invites have paid out. */
    public synchronized int rewardedCount(UUID inviter) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM invites WHERE inviter = ? AND rewarded_at IS NOT NULL")) {
            statement.setString(1, inviter.toString());
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? rows.getInt(1) : 0;
            }
        }
    }

    /** Everyone this player invited, newest first. */
    public synchronized List<Invite> invitedBy(UUID inviter) throws SQLException {
        return query("SELECT * FROM invites WHERE inviter = ? ORDER BY created_at DESC", inviter.toString());
    }

    private List<Invite> query(String sql, String arg) throws SQLException {
        List<Invite> result = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, arg);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    long rewarded = rows.getLong("rewarded_at");
                    boolean none = rows.wasNull();
                    result.add(new Invite(
                            UUID.fromString(rows.getString("invitee")), rows.getString("invitee_name"),
                            UUID.fromString(rows.getString("inviter")), rows.getString("inviter_name"),
                            Instant.ofEpochMilli(rows.getLong("created_at")),
                            none ? null : Instant.ofEpochMilli(rewarded),
                            rows.getInt("inviter_paid") == 1, rows.getInt("blocked") == 1));
                }
            }
        }
        return result;
    }

    @Override
    public synchronized void close() throws SQLException {
        connection.close();
    }
}
