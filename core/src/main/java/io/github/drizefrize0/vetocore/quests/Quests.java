package io.github.drizefrize0.vetocore.quests;

import io.github.drizefrize0.vetocore.founder.FounderWindow;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

/**
 * Daily and weekly quests plus login streaks. Progress lives in memory while a player is online and
 * is saved every minute, on quit and when a quest is done. Placed blocks don't count (no place-and-break
 * farming), and neither do mobs from spawners.
 */
public final class Quests implements Listener, CommandExecutor {

    public record Settings(boolean enabled, ZoneId zone, int dailyCount, List<QuestDef> daily, List<QuestDef> weekly,
                           List<Integer> streakRewards, List<String> streakCommands) {
    }

    private static final String PLACED = "veto_placed";

    /** One online player's quests for the current day and week. */
    private static final class Session {
        final String day;
        final String week;
        final List<QuestDef> daily;
        final List<QuestDef> weekly;
        final Map<String, Integer> progress = new ConcurrentHashMap<>(); // period|id -> progress, -1 = done
        final Map<String, Boolean> dirty = new ConcurrentHashMap<>();

        Session(String day, String week, List<QuestDef> daily, List<QuestDef> weekly) {
            this.day = day;
            this.week = week;
            this.daily = daily;
            this.weekly = weekly;
        }
    }

    private final Plugin plugin;
    private final QuestStore store;
    private final Supplier<Settings> settings;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();

    public Quests(Plugin plugin, QuestStore store, Supplier<Settings> settings) {
        this.plugin = plugin;
        this.store = store;
        this.settings = settings;
    }

    public void start() {
        // Every minute: playtime quests, save progress, and swap to new quests after midnight.
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                Session s = sessions.get(p.getUniqueId());
                if (s == null) {
                    continue;
                }
                LocalDate today = LocalDate.now(settings.get().zone());
                if (!s.day.equals(QuestRules.dayKey(today)) || !s.week.equals(QuestRules.weekKey(today))) {
                    flush(p.getUniqueId(), s);
                    load(p);
                    continue;
                }
                progress(p, QuestDef.Type.PLAYTIME, "MINUTE", 1);
            }
            sessions.forEach(this::flush);
        }, 1200L, 1200L);
        Bukkit.getOnlinePlayers().forEach(this::load);
    }

    public void stop() {
        sessions.forEach(this::flush);
    }

    // ---- loading and saving -----------------------------------------------------------------

    private void load(Player player) {
        Settings st = settings.get();
        if (!st.enabled()) {
            return;
        }
        UUID uuid = player.getUniqueId();
        LocalDate today = LocalDate.now(st.zone());
        String day = QuestRules.dayKey(today);
        String week = QuestRules.weekKey(today);
        Session s = new Session(day, week,
                QuestRules.pick(st.daily(), st.dailyCount(), uuid, day),
                QuestRules.pick(st.weekly(), 1, uuid, week));
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                store.load(uuid, day).forEach((id, p) -> s.progress.put(day + "|" + id, p));
                store.load(uuid, week).forEach((id, p) -> s.progress.put(week + "|" + id, p));
                sessions.put(uuid, s);
                loginStreak(player, today, st);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not load quests for " + player.getName(), e);
            }
        });
    }

    private void flush(UUID uuid, Session s) {
        if (s.dirty.isEmpty()) {
            return;
        }
        Map<String, Integer> snapshot = new HashMap<>();
        for (String key : new ArrayList<>(s.dirty.keySet())) {
            s.dirty.remove(key);
            Integer p = s.progress.get(key);
            if (p != null && p >= 0) {
                snapshot.put(key, p);
            }
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> snapshot.forEach((key, p) -> {
            String[] parts = key.split("\\|", 2);
            try {
                store.save(uuid, parts[0], parts[1], p);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not save quest progress", e);
            }
        }));
    }

    private void loginStreak(Player player, LocalDate today, Settings st) throws Exception {
        UUID uuid = player.getUniqueId();
        QuestStore.Streak old = store.streak(uuid);
        int days = QuestRules.nextStreak(old == null ? null : old.last(), old == null ? 0 : old.days(), today);
        if (!store.recordLogin(uuid, today, days)) {
            return; // already rewarded today
        }
        int money = QuestRules.streakReward(days, st.streakRewards());
        Bukkit.getScheduler().runTask(plugin, () -> {
            run(st.streakCommands(), player, Integer.toString(money));
            if (player.isOnline()) {
                player.sendMessage(Component.text("🔥 Day " + days + " login streak! ", NamedTextColor.GOLD, TextDecoration.BOLD)
                        .append(Component.text("+$" + money + ". Come back tomorrow to keep it going. /quests",
                                NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false)));
            }
        });
    }

    // ---- progress -----------------------------------------------------------------------------

    private void progress(Player player, QuestDef.Type type, String target, int amount) {
        Session s = sessions.get(player.getUniqueId());
        if (s == null) {
            return;
        }
        check(player, s, s.day, s.daily, type, target, amount);
        check(player, s, s.week, s.weekly, type, target, amount);
    }

    private void check(Player player, Session s, String period, List<QuestDef> quests, QuestDef.Type type, String target, int amount) {
        for (QuestDef q : quests) {
            if (!q.matches(type, target)) {
                continue;
            }
            String key = period + "|" + q.id();
            int now = s.progress.getOrDefault(key, 0);
            if (now < 0) {
                continue; // done
            }
            int next = Math.min(q.amount(), now + amount);
            s.progress.put(key, next);
            s.dirty.put(key, true);
            if (next >= q.amount()) {
                s.progress.put(key, -1);
                s.dirty.remove(key);
                finish(player, period, q);
            }
        }
    }

    private void finish(Player player, String period, QuestDef q) {
        UUID uuid = player.getUniqueId();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                if (!store.complete(uuid, period, q.id(), q.amount())) {
                    return;
                }
                Bukkit.getScheduler().runTask(plugin, () -> {
                    run(q.rewards(), player, "");
                    if (player.isOnline()) {
                        player.sendMessage(Component.text("✔ Quest done: ", NamedTextColor.GREEN, TextDecoration.BOLD)
                                .append(Component.text(q.name(), NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false)));
                        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not finish quest " + q.id() + " for " + player.getName(), e);
            }
        });
    }

    private void run(List<String> templates, Player player, String amount) {
        for (String template : templates) {
            try {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                        FounderWindow.command(template.replace("%amount%", amount), player.getName(), player.getUniqueId().toString()));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Skipped quest reward for " + player.getName() + ": " + e.getMessage());
                return;
            }
        }
    }

    // ---- events -------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        load(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Session s = sessions.remove(event.getPlayer().getUniqueId());
        if (s != null) {
            flush(event.getPlayer().getUniqueId(), s);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        event.getBlockPlaced().setMetadata(PLACED, new FixedMetadataValue(plugin, true));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        if (player.getGameMode() != GameMode.SURVIVAL) {
            return;
        }
        if (block.getBlockData() instanceof Ageable crop) {
            if (crop.getAge() >= crop.getMaximumAge()) {
                progress(player, QuestDef.Type.HARVEST, block.getType().name(), 1);
            }
            return;
        }
        if (block.hasMetadata(PLACED)) {
            block.removeMetadata(PLACED, plugin);
            return;
        }
        progress(player, QuestDef.Type.MINE, block.getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || event.getEntity() instanceof Player) {
            return;
        }
        if (event.getEntity().getEntitySpawnReason() == CreatureSpawnEvent.SpawnReason.SPAWNER) {
            return;
        }
        progress(killer, QuestDef.Type.KILL, event.getEntity().getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() == PlayerFishEvent.State.CAUGHT_FISH && event.getCaught() instanceof Item item) {
            progress(event.getPlayer(), QuestDef.Type.FISH, item.getItemStack().getType().name(), 1);
        }
    }

    // ---- /quests ------------------------------------------------------------------------------

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Players only.");
            return true;
        }
        Session s = sessions.get(player.getUniqueId());
        if (s == null) {
            player.sendMessage(Component.text(settings.get().enabled() ? "Your quests are still loading. Try again in a second."
                    : "Quests are off right now.", NamedTextColor.GRAY));
            return true;
        }
        player.sendMessage(Component.text("❄ Daily quests", NamedTextColor.AQUA, TextDecoration.BOLD)
                .append(Component.text("  (new ones at midnight)", NamedTextColor.DARK_GRAY).decoration(TextDecoration.BOLD, false)));
        s.daily.forEach(q -> player.sendMessage(line(q, s.progress.getOrDefault(s.day + "|" + q.id(), 0))));
        player.sendMessage(Component.text("❄ Weekly quest", NamedTextColor.AQUA, TextDecoration.BOLD));
        s.weekly.forEach(q -> player.sendMessage(line(q, s.progress.getOrDefault(s.week + "|" + q.id(), 0))));
        return true;
    }

    private static Component line(QuestDef q, int progress) {
        if (progress < 0) {
            return Component.text(" ✔ " + q.name(), NamedTextColor.GREEN);
        }
        return Component.text(" • " + q.name() + " ", NamedTextColor.WHITE)
                .append(Component.text(QuestRules.bar(progress, q.amount()), NamedTextColor.DARK_AQUA))
                .append(Component.text(" " + progress + "/" + q.amount(), NamedTextColor.GRAY));
    }
}
