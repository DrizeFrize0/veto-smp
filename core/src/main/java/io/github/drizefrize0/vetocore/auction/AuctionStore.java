package io.github.drizefrize0.vetocore.auction;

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
 * Auction house listings. Items are stored as bytes (Paper's own item format).
 * Status: active -> sold | returned (expired or cancelled, waiting for the seller to collect) -> collected.
 * Every change is one UPDATE ... WHERE status = 'active', so two buyers can never both win.
 */
public final class AuctionStore implements AutoCloseable {

    public record Listing(long id, UUID seller, String sellerName, byte[] item, long price, Instant expires, String status) {
    }

    private final Connection connection;

    public AuctionStore(Path file) throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite driver not found", e);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement s = connection.createStatement()) {
            s.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS listings (
                        id          INTEGER PRIMARY KEY AUTOINCREMENT,
                        seller      TEXT    NOT NULL,
                        seller_name TEXT    NOT NULL,
                        item        BLOB    NOT NULL,
                        price       INTEGER NOT NULL CHECK (price > 0),
                        created_at  INTEGER NOT NULL,
                        expires_at  INTEGER NOT NULL,
                        status      TEXT    NOT NULL DEFAULT 'active',
                        buyer       TEXT
                    )""");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS listings_status ON listings (status, expires_at)");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS listings_seller ON listings (seller, status)");
        }
    }

    public synchronized long add(UUID seller, String name, byte[] item, long price, Instant now, Instant expires) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement(
                "INSERT INTO listings (seller, seller_name, item, price, created_at, expires_at) VALUES (?, ?, ?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            s.setString(1, seller.toString());
            s.setString(2, name);
            s.setBytes(3, item);
            s.setLong(4, price);
            s.setLong(5, now.toEpochMilli());
            s.setLong(6, expires.toEpochMilli());
            s.executeUpdate();
            try (ResultSet keys = s.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1;
            }
        }
    }

    /** Active, unexpired listings, newest first. */
    public synchronized List<Listing> active(Instant now, int offset, int limit) throws SQLException {
        return query("SELECT * FROM listings WHERE status = 'active' AND expires_at > ? ORDER BY id DESC LIMIT ? OFFSET ?",
                now.toEpochMilli(), limit, offset);
    }

    public synchronized int countActive(Instant now) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("SELECT COUNT(*) FROM listings WHERE status = 'active' AND expires_at > ?")) {
            s.setLong(1, now.toEpochMilli());
            try (ResultSet r = s.executeQuery()) {
                return r.next() ? r.getInt(1) : 0;
            }
        }
    }

    /** The seller's active listings and items waiting to be collected. */
    public synchronized List<Listing> mine(UUID seller) throws SQLException {
        return query("SELECT * FROM listings WHERE seller = ? AND status IN ('active', 'returned') ORDER BY id DESC LIMIT 45",
                seller.toString());
    }

    public synchronized int countActiveBy(UUID seller, Instant now) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement(
                "SELECT COUNT(*) FROM listings WHERE seller = ? AND status = 'active' AND expires_at > ?")) {
            s.setString(1, seller.toString());
            s.setLong(2, now.toEpochMilli());
            try (ResultSet r = s.executeQuery()) {
                return r.next() ? r.getInt(1) : 0;
            }
        }
    }

    public synchronized Listing get(long id) throws SQLException {
        List<Listing> l = query("SELECT * FROM listings WHERE id = ?", id);
        return l.isEmpty() ? null : l.get(0);
    }

    /** Marks it sold if it's still for sale and the buyer isn't the seller. True = this buyer won it. */
    public synchronized boolean buy(long id, UUID buyer, Instant now) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement(
                "UPDATE listings SET status = 'sold', buyer = ? WHERE id = ? AND status = 'active' AND expires_at > ? AND seller <> ?")) {
            s.setString(1, buyer.toString());
            s.setLong(2, id);
            s.setLong(3, now.toEpochMilli());
            s.setString(4, buyer.toString());
            return s.executeUpdate() == 1;
        }
    }

    /** Undo a sale when the buyer turned out to have no money. */
    public synchronized void unbuy(long id) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("UPDATE listings SET status = 'active', buyer = NULL WHERE id = ? AND status = 'sold'")) {
            s.setLong(1, id);
            s.executeUpdate();
        }
    }

    /** Seller cancels: back to them via "collect". */
    public synchronized boolean cancel(long id, UUID seller) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement(
                "UPDATE listings SET status = 'returned' WHERE id = ? AND seller = ? AND status = 'active'")) {
            s.setLong(1, id);
            s.setString(2, seller.toString());
            return s.executeUpdate() == 1;
        }
    }

    /** Expired listings become 'returned' so sellers can collect them. Returns how many. */
    public synchronized int expire(Instant now) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement(
                "UPDATE listings SET status = 'returned' WHERE status = 'active' AND expires_at <= ?")) {
            s.setLong(1, now.toEpochMilli());
            return s.executeUpdate();
        }
    }

    /** Seller takes a returned item back. True = give it to them now. */
    public synchronized boolean collect(long id, UUID seller) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement(
                "UPDATE listings SET status = 'collected' WHERE id = ? AND seller = ? AND status = 'returned'")) {
            s.setLong(1, id);
            s.setString(2, seller.toString());
            return s.executeUpdate() == 1;
        }
    }

    /** Undo a collect when the seller logged out before the item reached them. */
    public synchronized void uncollect(long id) throws SQLException {
        try (PreparedStatement s = connection.prepareStatement("UPDATE listings SET status = 'returned' WHERE id = ? AND status = 'collected'")) {
            s.setLong(1, id);
            s.executeUpdate();
        }
    }

    private List<Listing> query(String sql, Object... args) throws SQLException {
        List<Listing> out = new ArrayList<>();
        try (PreparedStatement s = connection.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                s.setObject(i + 1, args[i]);
            }
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) {
                    out.add(new Listing(r.getLong("id"), UUID.fromString(r.getString("seller")), r.getString("seller_name"),
                            r.getBytes("item"), r.getLong("price"), Instant.ofEpochMilli(r.getLong("expires_at")), r.getString("status")));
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
