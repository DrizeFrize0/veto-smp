package io.github.drizefrize0.vetocore.showcase;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Display entities around the hub (leaderboards, notice board, floating icons), read from
 * plugins/VetoCore/showcase.yml. jado's pick (8 Dec): these replace DecentHolograms.
 *
 * Lifecycle rules, so they can never pile up:
 * - every entity is tagged vetocore:showcase = its id and is NOT persistent, so it is never saved with the chunk;
 * - when a chunk loads, its entries are spawned again; when it unloads, the server drops them;
 * - before spawning an id, any old entity with the same tag near that spot is removed;
 * - /showcase reload and plugin disable remove everything we spawned.
 * One task every 10 ticks moves animated ones (only with a player within their view range), one task every second
 * refreshes text that has a refresh time.
 */
public final class Showcase implements Listener, CommandExecutor {

    private static final long ANIMATE_TICKS = 10L;

    private final Plugin plugin;
    private final Supplier<Location> hubCenter;
    private final Function<String, String> placeholders;
    private final Supplier<Map<String, Object>> extra;
    private final NamespacedKey key;
    private final MiniMessage mini = MiniMessage.miniMessage();
    private final Map<String, UUID> alive = new HashMap<>();
    private final Map<String, Long> nextRefresh = new HashMap<>();
    private List<ShowcaseSpec.Entry> entries = List.of();
    private Location origin;
    private BukkitTask animate;
    private BukkitTask refresh;

    /** placeholders: fills %...% in a line (PlaceholderAPI when installed, else VetoCore's own). extra: more displays in
     * the same format that don't come from showcase.yml (the rent boards of the houses). */
    public Showcase(Plugin plugin, Supplier<Location> hubCenter, Function<String, String> placeholders,
                    Supplier<Map<String, Object>> extra) {
        this.plugin = plugin;
        this.hubCenter = hubCenter;
        this.placeholders = placeholders;
        this.extra = extra;
        this.key = new NamespacedKey(plugin, "showcase");
    }

    public void start() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        reload(Bukkit.getConsoleSender());
        animate = Bukkit.getScheduler().runTaskTimer(plugin, this::animate, 40L, ANIMATE_TICKS);
        refresh = Bukkit.getScheduler().runTaskTimer(plugin, this::refreshDue, 60L, 20L);
    }

    public void stop() {
        if (animate != null) {
            animate.cancel();
        }
        if (refresh != null) {
            refresh.cancel();
        }
        removeAll();
    }

    /** Reads showcase.yml again and re-creates every display. Returns how many entries loaded. */
    public int reload(CommandSender to) {
        removeAll();
        File file = new File(plugin.getDataFolder(), "showcase.yml");
        origin = blockCorner(hubCenter.get());
        if (!file.exists() || origin == null) {
            entries = List.of();
            if (origin == null && file.exists()) {
                to.sendMessage(Component.text("Showcase: no hub.center yet. Run /vetosetup hub first.", NamedTextColor.GOLD));
            }
            return 0;
        }
        ConfigurationSection section = YamlConfiguration.loadConfiguration(file).getConfigurationSection("displays");
        Map<String, Object> raw = new HashMap<>();
        if (section != null) {
            for (String id : section.getKeys(false)) {
                ConfigurationSection s = section.getConfigurationSection(id);
                raw.put(id, s == null ? section.get(id) : toMap(s));
            }
        }
        raw.putAll(extra.get());
        List<String> problems = new ArrayList<>();
        entries = ShowcaseSpec.parse(raw, problems);
        for (String p : problems) {
            to.sendMessage(Component.text("showcase.yml: " + p, NamedTextColor.RED));
            plugin.getLogger().warning("showcase.yml: " + p);
        }
        for (ShowcaseSpec.Entry e : entries) {
            Location at = locate(e);
            if (at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) {
                spawn(e);
            }
        }
        return entries.size();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            int n = reload(sender);
            sender.sendMessage(Component.text("Showcase: " + n + " displays loaded, " + alive.size() + " spawned.", NamedTextColor.AQUA));
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("info")) {
            sender.sendMessage(Component.text("Showcase: " + entries.size() + " entries, " + alive.size()
                    + " entities alive, hub centre " + (origin == null ? "not set" : origin.getBlockX() + " " + origin.getBlockY() + " " + origin.getBlockZ()),
                    NamedTextColor.AQUA));
            return true;
        }
        sender.sendMessage(Component.text("Usage: /showcase reload | /showcase info", NamedTextColor.RED));
        return true;
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        if (origin == null || !event.getWorld().equals(origin.getWorld())) {
            return;
        }
        for (ShowcaseSpec.Entry e : entries) {
            Location at = locate(e);
            if (at.getBlockX() >> 4 == event.getChunk().getX() && at.getBlockZ() >> 4 == event.getChunk().getZ() && !isAlive(e.id())) {
                // The chunk's entities load right after; spawn a tick later so the stale-tag sweep sees them.
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!isAlive(e.id())) {
                        spawn(e);
                    }
                });
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Interaction box)) {
            return;
        }
        String id = box.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (id == null) {
            return;
        }
        for (ShowcaseSpec.Entry e : entries) {
            if (e.id().equals(id) && e.command() != null) {
                event.setCancelled(true);
                Player p = event.getPlayer();
                p.performCommand(e.command().startsWith("/") ? e.command().substring(1) : e.command());
                return;
            }
        }
    }

    /**
     * showcase.yml positions are measured from the hub block's corner (58.5 = the middle of block 58). hub.center
     * comes back as the block's middle (x + 0.5, z + 0.5, for teleports), which put every display half a block
     * east and south (jado, 10 Dec: plinth blocks and clock hands off-centre). So snap back to the corner.
     */
    static Location blockCorner(Location c) {
        return c == null ? null : new Location(c.getWorld(), c.getBlockX(), c.getBlockY(), c.getBlockZ());
    }

        private Location locate(ShowcaseSpec.Entry e) {
        Location at = origin.clone().add(e.x(), e.y(), e.z());
        at.setYaw(e.yaw());
        at.setPitch(e.pitch());
        return at;
    }

    private boolean isAlive(String id) {
        UUID uuid = alive.get(id);
        if (uuid == null) {
            return false;
        }
        Entity en = Bukkit.getEntity(uuid);
        if (en == null || !en.isValid()) {
            alive.remove(id);
            return false;
        }
        return true;
    }

    private void spawn(ShowcaseSpec.Entry e) {
        Location at = locate(e);
        World world = at.getWorld();
        // Anything left from an older run with this id (e.g. a crash before onDisable) goes first.
        for (Entity old : world.getNearbyEntities(at, 2, 2, 2)) {
            if (e.id().equals(old.getPersistentDataContainer().get(key, PersistentDataType.STRING))) {
                old.remove();
            }
        }
        Entity spawned = switch (e.type()) {
            case TEXT -> world.spawn(at, TextDisplay.class, d -> {
                base(d, e);
                d.setLineWidth(e.lineWidth());
                d.setBackgroundColor(Color.fromARGB(e.background()));
                d.setShadowed(e.shadow());
                d.setAlignment(switch (e.align()) {
                    case LEFT -> TextDisplay.TextAlignment.LEFT;
                    case RIGHT -> TextDisplay.TextAlignment.RIGHT;
                    default -> TextDisplay.TextAlignment.CENTER;
                });
                d.text(render(e));
            });
            case ITEM -> world.spawn(at, ItemDisplay.class, d -> {
                base(d, e);
                Material m = Material.matchMaterial(e.item().toUpperCase(Locale.ROOT));
                d.setItemStack(new ItemStack(m == null || !m.isItem() ? Material.BARRIER : m));
            });
            case BLOCK -> world.spawn(at, BlockDisplay.class, d -> {
                base(d, e);
                Material m = Material.matchMaterial(e.block().toUpperCase(Locale.ROOT));
                d.setBlock((m == null || !m.isBlock() ? Material.BARRIER : m).createBlockData());
                if (e.isHand()) {
                    d.setTransformation(handTransform(e));
                } else {
                    // Block displays grow from their corner; shift so 'at' is the block's centre.
                    float h = (float) (-0.5 * e.scale());
                    d.setTransformation(new Transformation(new Vector3f(h, 0, h), new Quaternionf(),
                            new Vector3f((float) e.scale()), new Quaternionf()));
                }
            });
            case CLICK -> world.spawn(at, Interaction.class, d -> {
                tag(d, e);
                d.setInteractionWidth((float) e.width());
                d.setInteractionHeight((float) e.height());
                d.setResponsive(true);
            });
        };
        alive.put(e.id(), spawned.getUniqueId());
        if (e.refreshSeconds() > 0) {
            nextRefresh.put(e.id(), System.currentTimeMillis() + e.refreshSeconds() * 1000L);
        }
    }

    private void tag(Entity d, ShowcaseSpec.Entry e) {
        d.setPersistent(false);
        d.getPersistentDataContainer().set(key, PersistentDataType.STRING, e.id());
    }

    private void base(Display d, ShowcaseSpec.Entry e) {
        tag(d, e);
        d.setBillboard(switch (e.billboard()) {
            case CENTER -> Display.Billboard.CENTER;
            case VERTICAL -> Display.Billboard.VERTICAL;
            default -> Display.Billboard.FIXED;
        });
        if (e.glow() != null) {
            d.setGlowing(true);
            d.setGlowColorOverride(Color.fromRGB(e.glow()));
        }
        d.setViewRange((float) (e.view() / 64.0));
        if (e.brightness() >= 0) {
            d.setBrightness(new Display.Brightness(e.brightness(), e.brightness()));
        }
        d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                new Vector3f((float) e.scale()), new Quaternionf()));
    }

    private Component render(ShowcaseSpec.Entry e) {
        List<String> lines = new ArrayList<>(e.text().size());
        for (String line : e.text()) {
            lines.add(placeholders.apply(line));
        }
        return mini.deserialize(String.join("<newline>", lines));
    }

    private void refreshDue() {
        long now = System.currentTimeMillis();
        for (ShowcaseSpec.Entry e : entries) {
            Long due = nextRefresh.get(e.id());
            if (due == null || due > now || !isAlive(e.id())) {
                continue;
            }
            if (Bukkit.getEntity(alive.get(e.id())) instanceof TextDisplay d) {
                d.text(render(e));
            }
            nextRefresh.put(e.id(), now + e.refreshSeconds() * 1000L);
        }
    }

    private void animate() {
        long tick = Bukkit.getCurrentTick() + ANIMATE_TICKS;   // aim for where it should be when the move ends
        for (ShowcaseSpec.Entry e : entries) {
            if (!(e.animated() || e.isHand()) || !isAlive(e.id())) {
                continue;
            }
            if (!(Bukkit.getEntity(alive.get(e.id())) instanceof Display d) || !playerNear(d.getLocation(), e.view())) {
                continue;
            }
            if (e.isHand()) {
                d.setInterpolationDelay(0);
                d.setInterpolationDuration((int) ANIMATE_TICKS);
                d.setTransformation(handTransform(e));
                continue;
            }
            float s = (float) e.scale();
            Vector3f shift = new Vector3f(0, (float) ShowcaseSpec.bobOffset(tick, e.bob()), 0);
            Quaternionf turn = new Quaternionf(new AxisAngle4f(ShowcaseSpec.spinAngle(tick, e.spinSeconds()), 0, 1, 0));
            if (e.type() == ShowcaseSpec.Type.BLOCK) {
                // rotate around the block's centre: move the corner offset round with it
                Vector3f corner = new Vector3f(-0.5f * s, 0, -0.5f * s);
                turn.transform(corner);
                shift.set(corner.x, shift.y, corner.z);
            }
            d.setInterpolationDelay(0);
            d.setInterpolationDuration((int) ANIMATE_TICKS);
            d.setTransformation(new Transformation(shift, turn, new Vector3f(s), new Quaternionf()));
        }
    }

    /**
     * A clock hand: a thin bar from the dial's centre outwards, turned clockwise (as you look at the dial from
     * the front, yaw 0 = the dial faces south) to the real time in the entry's zone. The bar starts a little behind
     * the centre so the pivot is covered.
     */
    private static Transformation handTransform(ShowcaseSpec.Entry e) {
        double angle = ShowcaseSpec.handAngle(java.time.LocalTime.now(e.zone()), e.hand());
        Quaternionf turn = new Quaternionf(new AxisAngle4f((float) -angle, 0, 0, 1));
        float w = (float) e.handWidth();
        float len = (float) e.handLength();
        Vector3f shift = new Vector3f(-w / 2, -w, 0);
        turn.transform(shift);
        return new Transformation(shift, turn, new Vector3f(w, len + w, 0.06f), new Quaternionf());
    }

    private static boolean playerNear(Location at, double range) {
        double r2 = range * range;
        for (Player p : at.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(at) <= r2) {
                return true;
            }
        }
        return false;
    }

    private void removeAll() {
        for (UUID uuid : alive.values()) {
            Entity en = Bukkit.getEntity(uuid);
            if (en != null) {
                en.remove();
            }
        }
        alive.clear();
        nextRefresh.clear();
    }

    private static Map<String, Object> toMap(ConfigurationSection s) {
        Map<String, Object> m = new HashMap<>();
        for (String k : s.getKeys(false)) {
            Object v = s.get(k);
            m.put(k, v instanceof ConfigurationSection c ? toMap(c) : v);
        }
        return m;
    }
}
