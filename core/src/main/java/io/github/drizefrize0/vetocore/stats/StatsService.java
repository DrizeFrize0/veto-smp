package io.github.drizefrize0.vetocore.stats;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Reads stats files straight from disk, off the main thread, so /stats and /top never lag the server.
 * Minecraft saves these files every few minutes, so numbers can be a few minutes behind.
 */
public final class StatsService {

    public record Entry(UUID uuid, String name, long value) {
    }

    private static final long CACHE_MILLIS = 2 * 60 * 1000;

    private final Supplier<Path> statsDir;
    private final Function<UUID, String> nameOf;
    private final Map<PlayerStats.Stat, Cached> topCache = new ConcurrentHashMap<>();

    private record Cached(long at, List<Entry> entries) {
    }

    public StatsService(Supplier<Path> statsDir, Function<UUID, String> nameOf) {
        this.statsDir = statsDir;
        this.nameOf = nameOf;
    }

    public PlayerStats of(UUID uuid) {
        Path file = statsDir.get().resolve(uuid + ".json");
        try {
            return Files.isRegularFile(file) ? PlayerStats.parse(Files.readString(file, StandardCharsets.UTF_8))
                    : PlayerStats.EMPTY;
        } catch (IOException e) {
            return PlayerStats.EMPTY;
        }
    }

    /** The top players for a stat, cached for 2 minutes. */
    public List<Entry> top(PlayerStats.Stat stat, int limit) {
        long now = System.currentTimeMillis();
        Cached cached = topCache.get(stat);
        if (cached == null || now - cached.at() > CACHE_MILLIS) {
            cached = new Cached(now, compute(stat));
            topCache.put(stat, cached);
        }
        return cached.entries().subList(0, Math.min(limit, cached.entries().size()));
    }

    private List<Entry> compute(PlayerStats.Stat stat) {
        List<Entry> entries = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(statsDir.get(), "*.json")) {
            for (Path file : files) {
                String fileName = file.getFileName().toString();
                UUID uuid;
                try {
                    uuid = UUID.fromString(fileName.substring(0, fileName.length() - ".json".length()));
                } catch (IllegalArgumentException e) {
                    continue;
                }
                long value = of(uuid).get(stat);
                String name = nameOf.apply(uuid);
                if (value > 0 && name != null) {
                    entries.add(new Entry(uuid, name, value));
                }
            }
        } catch (IOException e) {
            return List.of();
        }
        entries.sort(Comparator.comparingLong(Entry::value).reversed().thenComparing(Entry::name));
        return List.copyOf(entries.subList(0, Math.min(25, entries.size())));
    }
}
