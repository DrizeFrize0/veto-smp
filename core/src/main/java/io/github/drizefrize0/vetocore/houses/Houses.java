package io.github.drizefrize0.vetocore.houses;

import io.github.drizefrize0.vetocore.economy.Money;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Campfire;
import org.bukkit.block.ShulkerBox;
import org.bukkit.block.structure.Mirror;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.GlowItemFrame;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Painting;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.structure.Structure;
import org.bukkit.util.BlockVector;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/**
 * The rentable spawn houses: who rents what, the weekly rent, and emptying a house when the rent ends.
 * Houses come from plugins/VetoCore/houses.yml (spawn generator), WorldGuard does the building rights
 * (HouseRegions), HouseCommand is /house and HouseListener the rules inside. Main thread only.
 *
 * Nobody loses their things: when a rental ends, everything the renter put in the room (blocks, chest contents,
 * item frames, dropped items) goes to storage for /house collect, then the room goes back to how it was.
 */
public final class Houses {

    /** What a player is told; ok = it worked. */
    public record Result(boolean ok, String message) {
        static Result ok(String message) {
            return new Result(true, message);
        }

        static Result fail(String message) {
            return new Result(false, message);
        }
    }

    private static final int ENTITY_WAIT_TICKS = 200;

    private final JavaPlugin plugin;
    private final HouseStore store;
    private final Supplier<HouseRules.Settings> settings;
    private final Supplier<Location> hubCenter;
    private final LongConsumer rentPaid;
    private final BoardLines boardLines;
    private final Clock clock;
    private final NamespacedKey originalKey;

    private Map<String, HouseSpec> specs = new LinkedHashMap<>();
    private final Map<String, Rental> rentals = new LinkedHashMap<>();
    private final Set<String> emptying = new HashSet<>();
    private Location hub;
    private boolean regionsReady;

    /** Own board lines for a rented house (clan name, campaign slogan): {top, bottom}, or null for the normal ones. */
    public interface BoardLines {
        String[] of(UUID owner, HouseType type);
    }

    /** rentPaid: called with every rent payment (the mayor's share is paid from it). */
    public Houses(JavaPlugin plugin, HouseStore store, Supplier<HouseRules.Settings> settings, Supplier<Location> hubCenter,
                  LongConsumer rentPaid, BoardLines boardLines, Clock clock) {
        this.plugin = plugin;
        this.store = store;
        this.settings = settings;
        this.hubCenter = hubCenter;
        this.rentPaid = rentPaid;
        this.boardLines = boardLines;
        this.clock = clock;
        this.originalKey = new NamespacedKey(plugin, "house_original");
    }

    public void start() throws SQLException {
        rentals.putAll(store.load());
        Bukkit.getPluginManager().registerEvents(new HouseListener(plugin, this), plugin);
        HouseClaims.hook(plugin, this);
        refresh();   // the boards need the houses right away
        // WorldGuard loads its regions after its own start.
        Bukkit.getScheduler().runTask(plugin, this::refresh);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L * 30, 20L * 60);
    }

    /** Reads houses.yml and hub.center again and makes the regions match. Runs on start and after /vetosetup hub. */
    public void refresh() {
        hub = hubCenter.get();
        List<String> problems = new ArrayList<>();
        Map<String, HouseSpec> found = new LinkedHashMap<>();
        File file = new File(plugin.getDataFolder(), "houses.yml");
        ConfigurationSection section = file.exists() ? YamlConfiguration.loadConfiguration(file).getConfigurationSection("homes") : null;
        if (section != null) {
            Map<String, Object> raw = new LinkedHashMap<>();
            for (String id : section.getKeys(false)) {
                ConfigurationSection s = section.getConfigurationSection(id);
                raw.put(id, s == null ? section.get(id) : s.getValues(false));
            }
            HouseSpec.parse(raw, problems).forEach(h -> found.put(h.id(), h));
        }
        problems.forEach(p -> plugin.getLogger().warning("houses.yml: " + p));
        specs = found;
        regionsReady = false;
        if (hub == null || found.isEmpty()) {
            return;
        }
        if (!Bukkit.getPluginManager().isPluginEnabled("WorldGuard")) {
            plugin.getLogger().warning("Houses can't be rented: WorldGuard isn't running.");
            return;
        }
        boolean all = true;
        for (HouseSpec h : found.values()) {
            all &= syncRegion(h);
        }
        regionsReady = all;
    }

    private boolean syncRegion(HouseSpec h) {
        try {
            return HouseRegions.sync(hub.getWorld(), h, hubPos(), rentals.get(h.id()));
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().log(Level.WARNING, "Could not set the WorldGuard region of house " + h.id(), e);
            return false;
        }
    }

    private HouseSpec.Pos hubPos() {
        return new HouseSpec.Pos(hub.getBlockX(), hub.getBlockY(), hub.getBlockZ());
    }

    // --- looking things up ---------------------------------------------------------------------------------

    public HouseRules.Settings settings() {
        return settings.get();
    }

    public Collection<HouseSpec> all() {
        return specs.values();
    }

    public HouseSpec spec(String id) {
        return specs.get(id);
    }

    /** The rental of a house, or null when it's free. */
    public Rental rental(String id) {
        return rentals.get(id);
    }

    /** The house whose room or doorway this spot is in, or null. */
    public HouseSpec at(Location at) {
        if (hub == null || at.getWorld() != hub.getWorld()) {
            return null;
        }
        int x = at.getBlockX() - hub.getBlockX(), y = at.getBlockY() - hub.getBlockY(), z = at.getBlockZ() - hub.getBlockZ();
        for (HouseSpec h : specs.values()) {
            if (h.contains(x, y, z)) {
                return h;
            }
        }
        return null;
    }

    boolean inRoom(HouseSpec h, Location at) {
        return h.inRoom(at.getBlockX() - hub.getBlockX(), at.getBlockY() - hub.getBlockY(), at.getBlockZ() - hub.getBlockZ());
    }

    public List<HouseSpec> ownedBy(UUID player) {
        List<HouseSpec> out = new ArrayList<>();
        for (HouseSpec h : specs.values()) {
            Rental r = rentals.get(h.id());
            if (r != null && !r.leaving && r.owner.equals(player)) {
                out.add(h);
            }
        }
        return out;
    }

    Location outside(HouseSpec h) {
        int[] out = h.outward();
        return block(h.outside()).add(0.5, 0, 0.5).setDirection(new Vector(out[0], 0, out[1]));
    }

    Location inside(HouseSpec h) {
        Location at = block(h.spawn()).add(0.5, 0, 0.5);
        at.setYaw(h.yaw());
        return at;
    }

    private Location block(HouseSpec.Pos p) {
        return new Location(hub.getWorld(), hub.getBlockX() + p.x(), hub.getBlockY() + p.y(), hub.getBlockZ() + p.z());
    }

    /** A test for blocks in rented rooms, so pasting the hub again can't wipe someone's house. */
    public SkipBlocks rentedRooms() {
        if (hub == null) {
            return (x, y, z) -> false;
        }
        List<HouseSpec> rented = specs.values().stream().filter(h -> rentals.containsKey(h.id())).toList();
        HouseSpec.Pos c = hubPos();
        return (x, y, z) -> {
            for (HouseSpec h : rented) {
                if (h.inRoom(x - c.x(), y - c.y(), z - c.z())) {
                    return true;
                }
            }
            return false;
        };
    }

    /** True = leave this world block alone. */
    public interface SkipBlocks {
        boolean test(int x, int y, int z);
    }

    // --- renting --------------------------------------------------------------------------------------------

    /** Why this player can't rent this house now, or null when they can (money is checked when paying). */
    String problem(Player player, HouseSpec h) {
        HouseRules.Settings s = settings.get();
        if (!s.enabled()) {
            return "Renting houses is off right now.";
        }
        if (!regionsReady || s.price(h) < 0) {
            return "This house can't be rented yet. Tell staff.";
        }
        if (rentals.containsKey(h.id())) {
            return h.label() + " is already rented.";
        }
        if (ownedBy(player.getUniqueId()).size() >= s.maxPerPlayer()) {
            return s.maxPerPlayer() == 1 ? "You already rent a house. Leave it first: /house unrent"
                    : "You already rent " + s.maxPerPlayer() + " houses, the most you can have.";
        }
        return null;
    }

    public Result rent(Player player, HouseSpec h) {
        String problem = problem(player, h);
        if (problem != null) {
            return Result.fail(problem);
        }
        HouseRules.Settings s = settings.get();
        long price = s.price(h);
        byte[] snapshot;
        try {
            snapshot = snapshot(h);
        } catch (IOException e) {
            return broken("could not save how " + h.id() + " looks", e);
        }
        Money money = Money.find();
        if (money == null) {
            return Result.fail("The economy isn't running. Tell staff.");
        }
        if (!money.take(player, price)) {
            return Result.fail("The first " + HouseRules.periodName(s.period()) + " costs " + HouseRules.money(price) + ". You have "
                    + HouseRules.money((long) money.balance(player)) + ".");
        }
        Rental rental = new Rental(h.id(), player.getUniqueId(), player.getName(), clock.instant().plus(s.period()), false, originalBlocks(h));
        try {
            if (!store.rent(rental, snapshot)) {
                money.give(player, price);
                return Result.fail(h.label() + " was just rented by someone else. You got your money back.");
            }
        } catch (SQLException e) {
            money.give(player, price);   // never keep money for a house that wasn't saved
            return broken("could not save the rental of " + h.id(), e);
        }
        rentals.put(h.id(), rental);
        markOriginalEntities(h);
        syncRegion(h);
        rentPaid.accept(price);
        plugin.getLogger().info("House " + h.id() + " rented by " + player.getName() + " for " + price);
        return Result.ok("🏠 " + h.label() + " is yours! Build and decorate inside, the walls and roof stay. " + HouseRules.money(price)
                + " is taken every " + HouseRules.periodName(s.period()) + ". Let friends build with /house trust <name>.");
    }

    /** Pays one more period now. */
    public Result payAhead(Player player, HouseSpec h) {
        Rental r = rentals.get(h.id());
        HouseRules.Settings s = settings.get();
        long price = s.price(h);
        if (price < 0) {
            return Result.fail("This house has no price. Tell staff.");
        }
        if (!HouseRules.canPayAhead(r.paidUntil, clock.instant(), s)) {
            return Result.fail("You're already paid up for " + HouseRules.left(Duration.between(clock.instant(), r.paidUntil)) + ". That's the most.");
        }
        if (!charge(r, player, price, s)) {
            return Result.fail("You need " + HouseRules.money(price) + ".");
        }
        return Result.ok("Paid " + HouseRules.money(price) + ". " + h.label() + " is yours for " + HouseRules.left(Duration.between(clock.instant(), r.paidUntil)) + ".");
    }

    /** Takes one rent and moves the date. False = not enough money (or it couldn't be saved, then they get it back). */
    private boolean charge(Rental r, OfflinePlayer payer, long price, HouseRules.Settings s) {
        Money money = Money.find();
        if (money == null || !money.take(payer, price)) {
            return false;
        }
        Instant next = HouseRules.extend(r.paidUntil, clock.instant(), s.period());
        try {
            store.setPaidUntil(r.house, next);
        } catch (SQLException e) {
            money.give(payer, price);
            plugin.getLogger().log(Level.WARNING, "Could not save the rent of house " + r.house + ", money given back", e);
            return false;
        }
        r.paidUntil = next;
        rentPaid.accept(price);
        return true;
    }

    /** Ends a rental (the renter left, staff evicted them, or the money ran out) and empties the house. */
    public Result end(HouseSpec h) {
        Rental r = rentals.get(h.id());
        if (r == null) {
            return Result.fail(h.label() + " isn't rented.");
        }
        if (!r.leaving) {
            try {
                store.setLeaving(h.id());
            } catch (SQLException e) {
                return broken("could not end the rental of " + h.id(), e);
            }
            r.leaving = true;
            syncRegion(h);
        }
        empty(h);
        return Result.ok(h.label() + " is free again. Everything that was put inside waits in /house collect.");
    }

    public Result setType(HouseSpec h, HouseType type) {
        try {
            store.setType(h.id(), type);
        } catch (SQLException e) {
            return broken("could not save the type of house " + h.id(), e);
        }
        rentals.get(h.id()).type = type;
        return Result.ok("🏠 " + h.label() + " is now a " + type.label.toLowerCase(java.util.Locale.ROOT).replace(" hq", " HQ") + ". " + type.hint);
    }

    public Result setRole(HouseSpec h, UUID uuid, String name, String role) {
        Rental r = rentals.get(h.id());
        try {
            store.setRole(h.id(), uuid, name, role);
        } catch (SQLException e) {
            return broken("could not save the players of house " + h.id(), e);
        }
        r.trusted.remove(uuid);
        r.banned.remove(uuid);
        if ("trusted".equals(role)) {
            r.trusted.put(uuid, name);
        } else if ("banned".equals(role)) {
            r.banned.put(uuid, name);
        }
        syncRegion(h);
        Player online = Bukkit.getPlayer(uuid);
        if ("banned".equals(role) && online != null) {
            keepOut(online, online.getLocation());
        }
        return Result.ok("");
    }

    /** The house this player is banned from at this spot, or null. Staff with vetocore.house.admin go anywhere. */
    HouseSpec bannedAt(Player player, Location at) {
        HouseSpec h = at(at);
        Rental r = h == null ? null : rentals.get(h.id());
        return r == null || !r.isBanned(player.getUniqueId()) || player.hasPermission(HouseCommand.ADMIN) ? null : h;
    }

    /** Puts a banned player who is inside in front of the door. */
    void keepOut(Player player, Location at) {
        HouseSpec h = bannedAt(player, at);
        if (h != null) {
            player.leaveVehicle();
            player.teleport(outside(h));
            player.sendMessage(Component.text("You're banned from " + rentals.get(h.id()).ownerName + "'s house.", NamedTextColor.RED));
        }
    }

    boolean anyBans() {
        for (Rental r : rentals.values()) {
            if (!r.banned.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** True once per block that came with the house: it's gone now, so it drops nothing. */
    boolean takeOriginal(HouseSpec h, Location at) {
        Rental r = rentals.get(h.id());
        int i = h.index(at.getBlockX() - hub.getBlockX(), at.getBlockY() - hub.getBlockY(), at.getBlockZ() - hub.getBlockZ());
        if (r == null || !r.original.get(i)) {
            return false;
        }
        r.original.clear(i);
        try {
            store.setOriginal(h.id(), r.original);
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Could not save house " + h.id(), e);
        }
        return true;
    }

    // --- every minute --------------------------------------------------------------------------------------

    private void tick() {
        HouseRules.Settings s = settings.get();
        Instant now = clock.instant();
        for (Rental r : List.copyOf(rentals.values())) {
            HouseSpec h = specs.get(r.house);
            if (h == null || hub == null) {
                continue;   // houses.yml is missing right now: change nothing
            }
            if (r.leaving) {
                empty(h);
                continue;
            }
            HouseRules.Status status = HouseRules.status(r.paidUntil, now, s.grace());
            if (!s.enabled() || status == HouseRules.Status.PAID) {
                continue;
            }
            long price = s.price(h);
            OfflinePlayer owner = Bukkit.getOfflinePlayer(r.owner);
            if (price < 0 || Money.find() == null) {
                continue;   // our problem, not the renter's
            }
            if (charge(r, owner, price, s)) {
                tell(owner, Component.text("🏠 Rent paid: " + HouseRules.money(price) + " for " + h.label() + ".", NamedTextColor.GRAY));
            } else if (status == HouseRules.Status.EXPIRED) {
                plugin.getLogger().info("House " + h.id() + ": " + r.ownerName + " didn't pay, emptying it.");
                end(h);
                tell(owner, Component.text("🏠 You lost " + h.label() + " because the rent wasn't paid. Your things wait in /house collect.", NamedTextColor.RED));
            }
        }
    }

    private static void tell(OfflinePlayer player, Component message) {
        if (player.getPlayer() != null) {
            player.getPlayer().sendMessage(message);
        }
    }

    /** Rent and storage reminders when someone joins. */
    void remind(Player player) {
        HouseRules.Settings s = settings.get();
        for (HouseSpec h : ownedBy(player.getUniqueId())) {
            Rental r = rentals.get(h.id());
            if (HouseRules.status(r.paidUntil, clock.instant(), s.grace()) != HouseRules.Status.PAID) {
                player.sendMessage(Component.text("🏠 The rent for " + h.label() + " is due: " + HouseRules.money(s.price(h)) + ". You have "
                        + HouseRules.left(Duration.between(clock.instant(), r.paidUntil.plus(s.grace()))) + " left before you lose it.", NamedTextColor.RED));
            }
        }
        try {
            int waiting = store.storedCount(player.getUniqueId());
            if (waiting > 0) {
                player.sendMessage(Component.text("🏠 " + waiting + " stacks from your old house wait for you: /house collect", NamedTextColor.GOLD));
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Could not read house storage", e);
        }
    }

    public Result collect(Player player) {
        int given = 0;
        try {
            for (HouseStore.Stored row : store.stored(player.getUniqueId(), 100)) {
                if (player.getInventory().firstEmpty() < 0) {
                    break;
                }
                ItemStack item = ItemStack.deserializeBytes(row.item());
                if (!store.takeStored(row.id())) {
                    continue;
                }
                given++;
                for (ItemStack rest : player.getInventory().addItem(item).values()) {
                    store.store(player.getUniqueId(), rest.serializeAsBytes());
                }
            }
            int left = store.storedCount(player.getUniqueId());
            if (given == 0) {
                return left == 0 ? Result.fail("Nothing is waiting for you.") : Result.fail("Your inventory is full. Make room first.");
            }
            return Result.ok("Got " + given + " stacks." + (left > 0 ? " " + left + " more wait: empty your inventory and run it again." : ""));
        } catch (SQLException e) {
            return broken("could not read the storage of " + player.getName(), e);
        }
    }

    // --- the room itself -------------------------------------------------------------------------------------

    private Block blockAt(HouseSpec h, int i) {
        int w = h.width(), l = h.length();
        return hub.getWorld().getBlockAt(hub.getBlockX() + h.min().x() + i % w, hub.getBlockY() + h.min().y() + i / (w * l),
                hub.getBlockZ() + h.min().z() + i / w % l);
    }

    private BitSet originalBlocks(HouseSpec h) {
        BitSet out = new BitSet(h.volume());
        for (int i = 0; i < h.volume(); i++) {
            out.set(i, !blockAt(h, i).getType().isAir());
        }
        return out;
    }

    private byte[] snapshot(HouseSpec h) throws IOException {
        Structure room = Bukkit.getStructureManager().createStructure();
        // Blocks only: with entities on, a walking hub pet or a rent board would be copied too.
        room.fill(block(h.min()), new BlockVector(h.width(), h.height(), h.length()), false);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Bukkit.getStructureManager().saveStructure(out, room);
        return out.toByteArray();
    }

    /** Frames and paintings that hang in the empty house belong to it: they stay when a renter leaves. */
    private void markOriginalEntities(HouseSpec h) {
        for (Entity e : belongings(h)) {
            e.getPersistentDataContainer().set(originalKey, PersistentDataType.BYTE, (byte) 1);
        }
    }

    /** Entities in the room that a player placed or dropped: frames, paintings, armour stands, items. */
    private List<Entity> belongings(HouseSpec h) {
        Location a = block(h.min());
        BoundingBox box = new BoundingBox(a.getX(), a.getY(), a.getZ(), a.getX() + h.width(), a.getY() + h.height(), a.getZ() + h.length());
        List<Entity> out = new ArrayList<>();
        for (Entity e : hub.getWorld().getNearbyEntities(box)) {
            boolean thing = e instanceof ItemFrame || e instanceof Painting || e instanceof Item || e instanceof ArmorStand stand && !stand.isMarker();
            // Shop plugins show an item that nobody can pick up: that isn't anyone's.
            thing &= !(e instanceof Item item) || item.canPlayerPickup() && item.getPickupDelay() < 1000;
            if (thing && inRoom(h, e.getLocation()) && !e.getPersistentDataContainer().has(originalKey)) {
                out.add(e);
            }
        }
        return out;
    }

    /** Loads the house (entities load a moment after the blocks), then empties it. */
    private void empty(HouseSpec h) {
        if (!emptying.add(h.id())) {
            return;
        }
        World world = hub.getWorld();
        Set<Chunk> chunks = new HashSet<>();
        Location a = block(h.min()), b = block(h.max());
        for (int cx = a.getBlockX() >> 4; cx <= b.getBlockX() >> 4; cx++) {
            for (int cz = a.getBlockZ() >> 4; cz <= b.getBlockZ() >> 4; cz++) {
                Chunk chunk = world.getChunkAt(cx, cz);
                chunk.addPluginChunkTicket(plugin);
                chunks.add(chunk);
            }
        }
        emptyWhenLoaded(h, chunks, ENTITY_WAIT_TICKS);
    }

    private void emptyWhenLoaded(HouseSpec h, Set<Chunk> chunks, int ticksLeft) {
        if (chunks.stream().allMatch(Chunk::isEntitiesLoaded)) {
            try {
                emptyNow(h);
            } catch (SQLException | IOException | RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Could not empty house " + h.id() + ". Trying again in a minute.", e);
            } finally {
                release(h, chunks);
            }
        } else if (ticksLeft <= 0) {
            plugin.getLogger().warning("House " + h.id() + " didn't load. Trying again in a minute.");
            release(h, chunks);
        } else {
            Bukkit.getScheduler().runTaskLater(plugin, () -> emptyWhenLoaded(h, chunks, ticksLeft - 5), 5L);
        }
    }

    private void release(HouseSpec h, Set<Chunk> chunks) {
        emptying.remove(h.id());
        chunks.forEach(c -> c.removePluginChunkTicket(plugin));
    }

    private void emptyNow(HouseSpec h) throws SQLException, IOException {
        Rental r = rentals.get(h.id());
        if (r == null || !r.leaving) {
            return;
        }
        byte[] snapshot = store.snapshot(h.id());
        if (snapshot == null) {
            throw new IOException("no snapshot of the room");
        }
        Structure room = Bukkit.getStructureManager().loadStructure(new ByteArrayInputStream(snapshot));
        for (Player p : hub.getWorld().getPlayers()) {
            if (h.equals(at(p.getLocation()))) {
                p.closeInventory();
                p.teleport(outside(h));
            }
        }
        // Copy first, save, and only then clear: if saving fails, the house is untouched and we try again.
        List<Entity> entities = belongings(h);
        List<byte[]> items = new ArrayList<>();
        for (int i = 0; i < h.volume(); i++) {
            contents(blockAt(h, i), r.original.get(i), items);
        }
        for (Entity e : entities) {
            contents(e, items);
        }
        store.finish(h.id(), r.owner, items);
        rentals.remove(h.id());
        entities.forEach(Entity::remove);
        for (int i = 0; i < h.volume(); i++) {
            HouseShops.remove(plugin, blockAt(h, i));
        }
        restore(h, room);
        syncRegion(h);
        plugin.getLogger().info("House " + h.id() + " emptied, " + items.size() + " stacks saved for " + r.ownerName);
    }

    private void restore(HouseSpec h, Structure room) {
        for (int i = 0; i < h.volume(); i++) {
            Block block = blockAt(h, i);
            if (block.getState(false) instanceof InventoryHolder holder) {
                own(block, holder).clear();   // nothing may spill when the block goes
            }
            block.setType(Material.AIR, false);
        }
        room.place(block(h.min()), false, StructureRotation.NONE, Mirror.NONE, 0, 1f, new Random());
    }

    /** Staff: puts an empty house back to how it was before the last renter. */
    public Result reset(HouseSpec h) {
        if (rentals.containsKey(h.id())) {
            return Result.fail(h.label() + " is rented. Use /house evict " + h.id() + " instead.");
        }
        try {
            byte[] snapshot = store.snapshot(h.id());
            if (snapshot == null) {
                return Result.fail("Nobody has rented " + h.label() + " yet, so there's nothing to put back.");
            }
            restore(h, Bukkit.getStructureManager().loadStructure(new ByteArrayInputStream(snapshot)));
            return Result.ok(h.label() + " is back to how it was.");
        } catch (SQLException | IOException e) {
            return broken("could not reset house " + h.id(), e);
        }
    }

    /** This block's own slots: a double chest would hand out the other half too. */
    private static Inventory own(Block block, InventoryHolder holder) {
        return holder instanceof org.bukkit.block.Chest chest ? chest.getBlockInventory() : holder.getInventory();
    }

    private static void contents(Block block, boolean original, List<byte[]> out) {
        if (block.getType().isAir()) {
            return;
        }
        BlockState state = block.getState(false);
        if (!original) {
            ItemStack silk = new ItemStack(Material.NETHERITE_PICKAXE);
            silk.addUnsafeEnchantment(Enchantment.SILK_TOUCH, 1);
            block.getDrops(silk).forEach(drop -> add(drop, out));
        }
        if (state instanceof ShulkerBox && !original) {
            return;   // its drop already holds what's inside
        }
        if (state instanceof InventoryHolder holder) {
            for (ItemStack item : own(block, holder).getContents()) {
                add(item, out);
            }
        } else if (state instanceof Campfire fire) {
            for (int slot = 0; slot < fire.getSize(); slot++) {
                add(fire.getItem(slot), out);
            }
        }
    }

    private static void contents(Entity e, List<byte[]> out) {
        if (e instanceof Item item) {
            add(item.getItemStack(), out);
        } else if (e instanceof ItemFrame frame) {
            add(new ItemStack(e instanceof GlowItemFrame ? Material.GLOW_ITEM_FRAME : Material.ITEM_FRAME), out);
            add(frame.getItem(), out);
        } else if (e instanceof Painting) {
            add(new ItemStack(Material.PAINTING), out);
        } else if (e instanceof ArmorStand stand) {
            add(new ItemStack(Material.ARMOR_STAND), out);
            for (EquipmentSlot slot : List.of(EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
                add(stand.getEquipment().getItem(slot), out);
            }
        }
    }

    private static void add(ItemStack item, List<byte[]> out) {
        if (item != null && !item.isEmpty()) {
            out.add(item.serializeAsBytes());
        }
    }

    private Result broken(String what, Exception e) {
        plugin.getLogger().log(Level.WARNING, "Houses: " + what, e);
        return Result.fail("Something went wrong. Tell staff.");
    }

    // --- the rent boards -----------------------------------------------------------------------------------

    /** %vetocore_house_west_1_a% (who) and _b (price): the two changing lines of the board next to each door. */
    public String placeholder(String key) {
        if (!key.matches("house_.+_[ab]")) {
            return null;
        }
        HouseSpec h = specs.get(key.substring(6, key.length() - 2).replace('_', '-'));
        if (h == null) {
            return null;
        }
        Rental r = rentals.get(h.id());
        HouseRules.Settings s = settings.get();
        boolean first = key.endsWith("_a");
        if (r != null) {
            String[] own = boardLines.of(r.owner, r.type);
            if (own != null) {   // written by players: no tags or placeholders
                return (first ? "<#FFD54F>" : "<gray>") + own[first ? 0 : 1].replaceAll("[<>%\\\\]", "");
            }
            return first ? "<#FFD54F>" + r.ownerName : "<gray>" + (r.type == HouseType.HOME ? "lives here" : r.type.label);
        }
        long price = s.price(h);
        return !s.enabled() || price < 0 ? (first ? "<gray>Not for rent" : "") : first ? "<#69F0AE>FOR RENT"
                : "<white>" + HouseRules.money(price) + "<gray>/" + HouseRules.periodName(s.period());
    }

    /** Board text and click box per house, in showcase.yml's format. */
    public Map<String, Object> boards() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (HouseSpec h : specs.values()) {
            int[] o = h.outward();
            // The sign block is the air in front of the wall: hang the text just off the wall behind it.
            double x = h.sign().x() + 0.5 - o[0] * 0.44, z = h.sign().z() + 0.5 - o[1] * 0.44;
            int yaw = o[0] > 0 ? -90 : o[0] < 0 ? 90 : o[1] > 0 ? 0 : 180;
            String key = h.id().replace('-', '_');
            out.put("house_" + key, Map.of("type", "text", "at", List.of(x, (double) h.sign().y(), z), "yaw", yaw,
                    "text", List.of("<#7CC7FF><b>" + h.label() + "</b>",
                            "%vetocore_house_" + key + "_a%", "%vetocore_house_" + key + "_b%"),
                    "scale", 0.6, "line-width", 90, "refresh", 5, "brightness", 15, "view", 32));
            out.put("house_" + key + "_click", Map.of("type", "click", "at", List.of(h.sign().x() + 0.5, (double) h.sign().y(), h.sign().z() + 0.5),
                    "size", List.of(1.0, 0.9), "command", "house info " + h.id()));
        }
        return out;
    }
}
