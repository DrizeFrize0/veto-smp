package io.github.drizefrize0.vetocore.stats;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlayerStatsTest {

    private static final String FILE = """
            {"stats":{
              "minecraft:custom":{"minecraft:play_time":144000,"minecraft:deaths":3,"minecraft:mob_kills":40,
                "minecraft:player_kills":2,"minecraft:walk_one_cm":250000,"minecraft:sprint_one_cm":50000},
              "minecraft:mined":{"minecraft:stone":100,"minecraft:diamond_ore":5}
            },"DataVersion":4189}
            """;

    @Test
    void readsMinecraftStatsFile() {
        PlayerStats stats = PlayerStats.parse(FILE);
        assertEquals(120, stats.playtimeMinutes(), "144000 ticks = 2 hours");
        assertEquals(3, stats.deaths());
        assertEquals(40, stats.mobKills());
        assertEquals(2, stats.playerKills());
        assertEquals(105, stats.blocksMined());
        assertEquals(3, stats.walkedKm());
    }

    @Test
    void brokenFilesCountAsZero() {
        assertEquals(PlayerStats.EMPTY, PlayerStats.parse("not json"));
        assertEquals(PlayerStats.EMPTY, PlayerStats.parse("{}"));
        assertEquals(PlayerStats.EMPTY, PlayerStats.parse("[1,2]"));
        assertEquals(0, PlayerStats.parse("{\"stats\":{\"minecraft:custom\":{\"minecraft:deaths\":\"lots\"}}}").deaths());
    }

    @Test
    void topSortsHighestFirstAndSkipsUnknownPlayers(@TempDir Path dir) throws IOException {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID ghost = UUID.randomUUID();
        Files.writeString(dir.resolve(a + ".json"), "{\"stats\":{\"minecraft:custom\":{\"minecraft:deaths\":1}}}");
        Files.writeString(dir.resolve(b + ".json"), "{\"stats\":{\"minecraft:custom\":{\"minecraft:deaths\":9}}}");
        Files.writeString(dir.resolve(ghost + ".json"), "{\"stats\":{\"minecraft:custom\":{\"minecraft:deaths\":50}}}");
        Files.writeString(dir.resolve("junk.json"), "{}");
        Map<UUID, String> names = Map.of(a, "Alex", b, "Steve");
        StatsService service = new StatsService(() -> dir, names::get);

        List<StatsService.Entry> top = service.top(PlayerStats.Stat.DEATHS, 10);
        assertEquals(List.of("Steve", "Alex"), top.stream().map(StatsService.Entry::name).toList());
        assertEquals(9, top.get(0).value());
        assertEquals(1, service.top(PlayerStats.Stat.DEATHS, 1).size());
        assertEquals(0, service.top(PlayerStats.Stat.PVP, 10).size(), "players with 0 are left out");
    }
}
