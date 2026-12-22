package io.github.drizefrize0.vetocore.leaderboard;

import io.github.drizefrize0.vetocore.economy.Money;
import io.github.drizefrize0.vetocore.stats.PlayerStats;
import io.github.drizefrize0.vetocore.stats.StatsService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;

/**
 * Keeps the spawn leaderboards up to date every 2 minutes, so a hologram reading a placeholder only
 * ever reads a ready list and never lags the server. Stats come from the stats files (off the main
 * thread), coins from the economy (on the main thread, which Vault needs).
 */
public final class Leaderboards {

    private static final long PERIOD_TICKS = 20L * 120;
    private static final int SIZE = 10;

    private final Map<String, List<LeaderboardText.Row>> boards = new ConcurrentHashMap<>();
    private final StatsService stats;
    private final Supplier<Money> money;

    public Leaderboards(StatsService stats, Supplier<Money> money) {
        this.stats = stats;
        this.money = money;
        for (String board : LeaderboardText.BOARDS) {
            boards.put(board, List.of());
        }
    }

    public void start(Plugin plugin) {
        Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::refreshStats, 40L, PERIOD_TICKS);
        Bukkit.getScheduler().runTaskTimer(plugin, this::refreshCoins, 60L, PERIOD_TICKS);
    }

    /** Null when the key isn't a top_ placeholder, so other placeholders still get their turn. */
    public String placeholder(String key) {
        LeaderboardText.Query q = LeaderboardText.parse(key);
        return q == null ? null : LeaderboardText.answer(q, boards.getOrDefault(q.board(), List.of()));
    }

    /** Boards another feature keeps up to date itself (invites). */
    public void update(String board, List<LeaderboardText.Row> rows) {
        boards.put(board, List.copyOf(rows));
    }

    private void refreshStats() {
        put("playtime", PlayerStats.Stat.PLAYTIME);
        put("kills", PlayerStats.Stat.PVP);
        put("mobs", PlayerStats.Stat.KILLS);
        put("deaths", PlayerStats.Stat.DEATHS);
        put("mined", PlayerStats.Stat.MINED);
    }

    private void put(String board, PlayerStats.Stat stat) {
        boards.put(board, stats.top(stat, SIZE).stream()
                .map(e -> new LeaderboardText.Row(e.name(), e.value())).toList());
    }

    private void refreshCoins() {
        Money m = money.get();
        if (m == null) {
            return;
        }
        List<LeaderboardText.Row> rows = new ArrayList<>();
        for (OfflinePlayer p : Bukkit.getOfflinePlayers()) {
            if (p.getName() == null || !p.hasPlayedBefore() && !p.isOnline()) {
                continue;
            }
            double balance = m.balance(p);
            if (balance > 0) {
                rows.add(new LeaderboardText.Row(p.getName(), balance));
            }
        }
        rows.sort(Comparator.comparingDouble(LeaderboardText.Row::value).reversed()
                .thenComparing(LeaderboardText.Row::name));
        boards.put("coins", List.copyOf(rows.subList(0, Math.min(SIZE, rows.size()))));
    }
}
