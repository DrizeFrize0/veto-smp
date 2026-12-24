package io.github.drizefrize0.vetocore.houses;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

class HouseTest {

    private static final Duration WEEK = Duration.ofDays(7);
    private static final Duration GRACE = Duration.ofDays(3);
    private static final Instant NOW = Instant.parse("2027-01-10T12:00:00Z");
    private final HouseRules.Settings s = new HouseRules.Settings(true, Map.of("low", 1500L, "high", 2500L), WEEK, GRACE, 1, 4, 10, 15, Set.of());

    private static Map<String, Object> house(int z) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", "The <b>Loft");
        m.put("tier", "high");
        m.put("min", List.of(-66, 33, z - 3));
        m.put("max", List.of(-60, 38, z + 3));
        m.put("door", List.of(-59, 33, z));
        m.put("sign", List.of(-58, 34, z + 1));
        m.put("spawn", List.of(-60, 33, z));
        m.put("yaw", 90);
        return m;
    }

    private static HouseSpec one(Map<String, Object> m) {
        List<String> problems = new ArrayList<>();
        HouseSpec h = HouseSpec.parse(Map.of("west-6", m), problems).get(0);
        assertEquals(List.of(), problems);
        return h;
    }

    @Test
    void readsAHouse() {
        HouseSpec h = one(house(0));
        assertEquals("The bLoft", h.label()); // tags can't get onto the boards
        assertEquals(2500, s.price(h));
        assertEquals(7 * 6 * 7, h.volume());
        assertArrayEquals(new int[] {1, 0}, h.outward()); // west side: the front looks east
        assertEquals(new HouseSpec.Pos(-58, 33, 0), h.outside());
        assertTrue(h.inRoom(-66, 38, 3));
        assertFalse(h.inRoom(-67, 38, 3));
        assertFalse(h.inRoom(-59, 33, 0)); // the door isn't the renter's
        assertTrue(h.contains(-59, 34, 0)); // but a banned player can't stand in it
        assertFalse(h.contains(-59, 35, 0));
    }

    @Test
    void everyRoomBlockHasItsOwnNumber() {
        HouseSpec h = one(house(0));
        Set<Integer> seen = new HashSet<>();
        for (int x = h.min().x(); x <= h.max().x(); x++) {
            for (int y = h.min().y(); y <= h.max().y(); y++) {
                for (int z = h.min().z(); z <= h.max().z(); z++) {
                    int i = h.index(x, y, z);
                    assertTrue(i >= 0 && i < h.volume() && seen.add(i));
                    // Houses.blockAt goes the other way with this maths
                    assertEquals(x, h.min().x() + i % h.width());
                    assertEquals(y, h.min().y() + i / (h.width() * h.length()));
                    assertEquals(z, h.min().z() + i / h.width() % h.length());
                }
            }
        }
    }

    @Test
    void skipsBrokenHousesAndSaysWhy() {
        Map<String, Object> homes = new LinkedHashMap<>();
        homes.put("good", house(0));
        homes.put("overlap", house(5));
        Map<String, Object> huge = house(50);
        huge.put("max", List.of(0, 38, 53));
        homes.put("huge", huge);
        Map<String, Object> inside = house(100);
        inside.put("door", List.of(-60, 33, 100));
        homes.put("door-inside", inside);
        Map<String, Object> half = house(150);
        half.put("min", List.of(-66.5, 33, 147));
        homes.put("half", half);
        homes.put("Bad Id", house(200));
        List<String> problems = new ArrayList<>();
        List<HouseSpec> out = HouseSpec.parse(homes, problems);
        assertEquals(List.of("good"), out.stream().map(HouseSpec::id).toList());
        assertEquals(5, problems.size(), problems.toString());
    }

    @Test
    void rentGoesPaidThenOverdueThenExpired() {
        assertEquals(HouseRules.Status.PAID, HouseRules.status(NOW.plusSeconds(1), NOW, GRACE));
        assertEquals(HouseRules.Status.OVERDUE, HouseRules.status(NOW, NOW, GRACE));
        assertEquals(HouseRules.Status.OVERDUE, HouseRules.status(NOW.minus(GRACE).plusSeconds(1), NOW, GRACE));
        assertEquals(HouseRules.Status.EXPIRED, HouseRules.status(NOW.minus(GRACE), NOW, GRACE));
    }

    @Test
    void payingLateGivesNoFreeDaysAndDowntimeIsNotCharged() {
        assertEquals(NOW.plus(Duration.ofDays(5)), HouseRules.extend(NOW.minus(Duration.ofDays(2)), NOW, WEEK));
        assertEquals(NOW.plus(WEEK), HouseRules.extend(NOW.minus(Duration.ofDays(30)), NOW, WEEK));
    }

    @Test
    void canPayFourWeeksAheadAtMost() {
        assertTrue(HouseRules.canPayAhead(NOW.plus(Duration.ofDays(21)), NOW, s));
        assertFalse(HouseRules.canPayAhead(NOW.plus(Duration.ofDays(22)), NOW, s));
    }

    @Test
    void theMayorGets15Percent() {
        assertEquals(225, HouseRules.mayorShare(1500, 15));
        assertEquals(375, HouseRules.mayorShare(2500, 15));
        assertEquals(0, HouseRules.mayorShare(1500, 0));
        assertEquals(1500, HouseRules.mayorShare(1500, 900));
    }

    @Test
    void storeSurvivesARestartAndNeverGivesThingsTwice() throws Exception {
        Path file = Files.createTempDirectory("h").resolve("houses.db");
        UUID owner = UUID.randomUUID();
        UUID friend = UUID.randomUUID();
        BitSet original = new BitSet();
        original.set(3);
        original.set(200);
        try (HouseStore store = new HouseStore(file)) {
            assertTrue(store.rent(new Rental("west-1", owner, "Nulyx", NOW, false, original), new byte[] {1, 2}));
            assertFalse(store.rent(new Rental("west-1", friend, "Other", NOW, false, original), new byte[] {9}));
            store.setRole("west-1", friend, "Friend", "trusted");
            store.setRole("west-1", friend, "Friend", "banned"); // one role at a time
            store.setPaidUntil("west-1", NOW.plus(WEEK));
            assertEquals(HouseType.HOME, store.load().get("west-1").type);
            store.setType("west-1", HouseType.CAMPAIGN);
            store.setLeaving("west-1");
        }
        try (HouseStore store = new HouseStore(file)) {
            Rental r = store.load().get("west-1");
            assertEquals(owner, r.owner);
            assertEquals(NOW.plus(WEEK), r.paidUntil);
            assertEquals(original, r.original);
            assertEquals(HouseType.CAMPAIGN, r.type);
            assertTrue(r.leaving);
            assertTrue(r.trusted.isEmpty());
            assertEquals(Map.of(friend, "Friend"), r.banned);
            assertFalse(r.canBuild(owner)); // it's being emptied
            assertArrayEquals(new byte[] {1, 2}, store.snapshot("west-1")); // the failed second rent changed nothing

            store.finish("west-1", owner, List.of(new byte[] {5}, new byte[] {6}));
            assertNull(store.load().get("west-1"));
            assertEquals(2, store.storedCount(owner));
            HouseStore.Stored first = store.stored(owner, 1).get(0);
            assertArrayEquals(new byte[] {5}, first.item());
            assertTrue(store.takeStored(first.id()));
            assertFalse(store.takeStored(first.id()));
            assertEquals(1, store.storedCount(owner));
        }
    }

    @Test
    void theDefaultConfigHasAPriceForBothFloors() {
        Map<String, Object> config = new Yaml().load(getClass().getClassLoader().getResourceAsStream("config.yml"));
        Map<?, ?> houses = (Map<?, ?>) config.get("houses");
        assertEquals(Map.of("low", 1500, "high", 2500), houses.get("prices"));
        assertEquals(15, houses.get("mayor-percent"));
    }
}
