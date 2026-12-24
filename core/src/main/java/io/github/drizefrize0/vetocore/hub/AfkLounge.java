package io.github.drizefrize0.vetocore.hub;

import java.net.InetSocketAddress;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The AFK lounge round the amethyst heart. Sitting there earns Nice List points: capped per day, never money. Enough points
 * unlock a chat tag. Two accounts on one connection don't both earn. /nicelist shows your points; staff (console in
 * hub-commands.txt) set the area: /nicelist zone add &lt;world&gt; &lt;x1&gt; &lt;y1&gt; &lt;z1&gt; &lt;x2&gt; &lt;y2&gt; &lt;z2&gt;, /nicelist zone clear.
 */
public final class AfkLounge implements Listener, TabExecutor {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final ZoneId ZONE = ZoneId.of("Asia/Amman");
    private static final int SAVE_EVERY = 30;        // seconds of progress a crash can cost

    private final JavaPlugin plugin;
    private final Consumer<Player> unlockTag;
    private final NamespacedKey key;
    private final Map<UUID, BossBar> bars = new HashMap<>();
    private final Map<UUID, NiceRules.State> states = new HashMap<>();
    private List<PortalRules> cached;
    private long second;

    /** unlockTag: gives the player the Nice List chat tag (does nothing if they have it). */
    public AfkLounge(JavaPlugin plugin, Consumer<Player> unlockTag) {
        this.plugin = plugin;
        this.unlockTag = unlockTag;
        this.key = new NamespacedKey(plugin, "nice_list");
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 60L, 20L);
    }

    /** The areas are stored like portals ("name;world;x1;y1;z1;x2;y2;z2;lounge"). Parsed once. */
    private List<PortalRules> zones() {
        if (cached == null) {
            cached = plugin.getConfig().getStringList("nice-list.zones").stream().map(PortalRules::parse)
                    .filter(Objects::nonNull).toList();
        }
        return cached;
    }

    private boolean inside(Player p) {
        Location l = p.getLocation();
        for (PortalRules z : zones()) {
            if (z.contains(l.getWorld().getName(), l.getBlockX(), l.getBlockY(), l.getBlockZ())) {
                return true;
            }
        }
        return false;
    }

    private int secondsPerPoint() {
        return Math.max(60, plugin.getConfig().getInt("nice-list.minutes-per-point", 15) * 60);
    }

    private int cap() {
        return Math.max(1, plugin.getConfig().getInt("nice-list.daily-cap", 8));
    }

    private int goal() {
        return Math.max(1, plugin.getConfig().getInt("nice-list.tag-points", 40));
    }

    private NiceRules.State read(Player p) {
        return NiceRules.State.parse(p.getPersistentDataContainer().get(key, PersistentDataType.STRING));
    }

    private void save(Player p, NiceRules.State s) {
        p.getPersistentDataContainer().set(key, PersistentDataType.STRING, s.store());
    }

    private void tick() {
        second++;
        if (zones().isEmpty() && states.isEmpty()) {
            return;
        }
        LocalDate today = LocalDate.now(ZONE);
        Set<UUID> here = new HashSet<>();
        Set<String> connections = new HashSet<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.isDead() || !inside(p)) {
                continue;
            }
            UUID id = p.getUniqueId();
            here.add(id);
            NiceRules.State before = states.computeIfAbsent(id, u -> read(p));
            InetSocketAddress address = p.getAddress();
            boolean first = address == null || address.getAddress() == null || connections.add(address.getAddress().getHostAddress());
            NiceRules.State now = first ? NiceRules.tick(before, today, secondsPerPoint(), cap()) : NiceRules.onDay(before, today);
            states.put(id, now);
            boolean point = now.points() > before.points();
            if (point || second % SAVE_EVERY == 0) {
                save(p, now);
            }
            if (point) {
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.2f);
                p.spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1.2, 0), 12, 0.4, 0.5, 0.4, 0.02);
                if (now.points() >= goal() && before.points() < goal()) {
                    unlockTag.accept(p);
                }
            }
            bar(p, now, first);
        }
        for (Iterator<Map.Entry<UUID, NiceRules.State>> it = states.entrySet().iterator(); it.hasNext();) {
            Map.Entry<UUID, NiceRules.State> e = it.next();
            if (here.contains(e.getKey())) {
                continue;
            }
            it.remove();
            BossBar bar = bars.remove(e.getKey());
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null) {
                save(p, e.getValue());
                if (bar != null) {
                    p.hideBossBar(bar);
                }
            }
        }
    }

    private void bar(Player p, NiceRules.State s, boolean earning) {
        String text = "<#B39DDB><b>AFK LOUNGE</b>  <white>" + s.points() + " Nice List point" + (s.points() == 1 ? "" : "s") + "  <gray>";
        if (!earning) {
            text += "Another account on your connection is earning";
        } else if (s.today() >= cap()) {
            text += "That's all for today, come back tomorrow";
        } else {
            text += "Next in " + NiceRules.left(s, secondsPerPoint()) + "  (" + s.today() + "/" + cap() + " today)";
        }
        float progress = s.today() >= cap() ? 1f : Math.max(0f, Math.min(1f, s.seconds() / (float) secondsPerPoint()));
        BossBar bar = bars.get(p.getUniqueId());
        if (bar == null) {
            bar = BossBar.bossBar(MINI.deserialize(text), progress, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
            bars.put(p.getUniqueId(), bar);
            p.showBossBar(bar);
        } else {
            bar.name(MINI.deserialize(text));
            bar.progress(progress);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        NiceRules.State s = states.remove(event.getPlayer().getUniqueId());
        bars.remove(event.getPlayer().getUniqueId());
        if (s != null) {
            save(event.getPlayer(), s);
        }
    }

    /** Plugin off: keep everyone's progress. */
    public void stop() {
        states.forEach((id, s) -> {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                save(p, s);
                BossBar bar = bars.get(id);
                if (bar != null) {
                    p.hideBossBar(bar);
                }
            }
        });
        states.clear();
        bars.clear();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length >= 1 && args[0].equalsIgnoreCase("zone") && sender.hasPermission("vetocore.setup")) {
            zone(sender, args);
            return true;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Usage: /nicelist zone add <world> <x1> <y1> <z1> <x2> <y2> <z2> | zone clear");
            return true;
        }
        NiceRules.State s = NiceRules.onDay(states.getOrDefault(p.getUniqueId(), read(p)), LocalDate.now(ZONE));
        p.sendMessage(MINI.deserialize("<#B39DDB><b>NICE LIST</b> <white>" + s.points() + " points <gray>(" + s.today() + "/" + cap() + " today)"));
        p.sendMessage(MINI.deserialize(s.points() >= goal()
                ? "<gray>You unlocked the lounge's chat tag: <white>/cosmetics"
                : "<gray>" + (goal() - s.points()) + " more unlock a chat tag you can't buy. Rest by the heart: <white>/warp afk"));
        return true;
    }

    private void zone(CommandSender sender, String[] args) {
        List<String> lines = plugin.getConfig().getStringList("nice-list.zones");
        if (args.length == 2 && args[1].equalsIgnoreCase("clear")) {
            lines = List.of();
        } else {
            PortalRules z = args.length == 9 && args[1].equalsIgnoreCase("add")
                    ? PortalRules.parse("lounge" + (lines.size() + 1) + ";" + String.join(";", Arrays.copyOfRange(args, 2, 9)) + ";lounge") : null;
            if (z == null) {
                sender.sendMessage("Usage: /nicelist zone add <world> <x1> <y1> <z1> <x2> <y2> <z2> | zone clear");
                return;
            }
            lines = PortalRules.withPortal(lines, z);
        }
        plugin.getConfig().set("nice-list.zones", lines);
        plugin.saveConfig();
        cached = null;
        sender.sendMessage("AFK lounge areas: " + lines.size());
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return args.length == 1 && sender.hasPermission("vetocore.setup") ? List.of("zone") : List.of();
    }
}
