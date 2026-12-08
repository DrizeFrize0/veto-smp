package io.github.drizefrize0.vetocore.events;

import io.github.drizefrize0.vetocore.bot.BotNotifier;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Announces the weekly event: Discord the day before, in game 1 hour and 10 minutes before, and a
 * title + Discord ping at the start. /event shows the next one, /event list the next four.
 */
public final class EventAnnouncer implements TabExecutor {

    private final Runnable onStart;

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEEE d MMM, h:mm a", Locale.ENGLISH);

    private final Plugin plugin;
    private final BotNotifier bot;
    private final Supplier<EventSchedule> schedule;
    private final Supplier<String> meetAt;
    private final Clock clock;
    private final Set<String> fired = new HashSet<>();

    public EventAnnouncer(Plugin plugin, BotNotifier bot, Supplier<EventSchedule> schedule, Supplier<String> meetAt,
                          Clock clock) {
        this(plugin, bot, schedule, meetAt, clock, () -> { });
    }

    /** onStart runs when an event starts (the hub firework show). */
    public EventAnnouncer(Plugin plugin, BotNotifier bot, Supplier<EventSchedule> schedule, Supplier<String> meetAt,
                          Clock clock, Runnable onStart) {
        this.onStart = onStart;
        this.plugin = plugin;
        this.bot = bot;
        this.schedule = schedule;
        this.meetAt = meetAt;
        this.clock = clock;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L * 10, 20L * 30);
    }

    private void tick() {
        EventSchedule s = schedule.get();
        if (s == null) {
            return;
        }
        Instant now = clock.instant();
        // Look a little back so the START stage (which fires just after the start time) is still found.
        EventSchedule.Occurrence next = s.next(now.minus(EventSchedule.WINDOW));
        for (EventSchedule.Stage stage : EventSchedule.due(next, now)) {
            if (fired.add(next.number() + ":" + stage)) {
                announce(next, stage);
            }
        }
        if (fired.size() > 50) {
            fired.clear(); // old keys can't fire again anyway (outside their window)
        }
    }

    private void announce(EventSchedule.Occurrence o, EventSchedule.Stage stage) {
        String name = o.event().name();
        String meet = meetAt.get();
        switch (stage) {
            case DAY -> { } // Discord only
            case HOUR -> broadcast("🏆 " + name + " starts in 1 hour! " + o.event().description());
            case TEN_MINUTES -> broadcast("🏆 " + name + " starts in 10 minutes. " + meet);
            case START -> {
                Title title = Title.title(Component.text(name.toUpperCase(Locale.ROOT), NamedTextColor.GOLD, TextDecoration.BOLD),
                        Component.text("is starting! " + meet, NamedTextColor.YELLOW),
                        Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofSeconds(1)));
                for (Player player : Bukkit.getOnlinePlayers()) {
                    player.showTitle(title);
                    player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1f);
                }
                broadcast("🏆 " + name + " is starting now! " + meet);
                onStart.run();
            }
        }
        plugin.getLogger().info("Event reminder: " + name + " (" + stage + ")");
        bot.send("event", Map.of("stage", stage.name().toLowerCase(Locale.ROOT), "name", name,
                "description", o.event().description(), "start", o.start().toEpochMilli(), "meet", meet));
    }

    private static void broadcast(String text) {
        Bukkit.broadcast(Component.text(text, NamedTextColor.GOLD));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        EventSchedule s = schedule.get();
        if (s == null) {
            sender.sendMessage(Component.text("Weekly events are off.", NamedTextColor.GRAY));
            return true;
        }
        Instant now = clock.instant();
        if (args.length >= 1 && args[0].equalsIgnoreCase("list")) {
            Component message = Component.text("Next events (Amman time):", NamedTextColor.GOLD);
            for (EventSchedule.Occurrence o : s.upcoming(now, 4)) {
                message = message.append(Component.newline()).append(Component.text(
                        " " + WHEN.format(o.start().atZone(s.zone())) + "  " + o.event().name(), NamedTextColor.YELLOW));
            }
            sender.sendMessage(message);
            return true;
        }
        EventSchedule.Occurrence next = s.next(now);
        sender.sendMessage(Component.text("Next event: ", NamedTextColor.GOLD)
                .append(Component.text(next.event().name(), NamedTextColor.YELLOW, TextDecoration.BOLD))
                .append(Component.text(" in " + countdown(Duration.between(now, next.start())), NamedTextColor.GOLD)));
        sender.sendMessage(Component.text(next.event().description(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text(WHEN.format(next.start().atZone(s.zone())) + " (Amman). " + meetAt.get()
                + "  /event list for more.", NamedTextColor.GRAY));
        return true;
    }

    /** "2d 4h", "3h 12m" or "8m". */
    public static String countdown(Duration left) {
        long minutes = Math.max(0, left.toMinutes());
        long days = minutes / 1440;
        long hours = (minutes % 1440) / 60;
        long mins = minutes % 60;
        if (days > 0) {
            return days + "d " + hours + "h";
        }
        if (hours > 0) {
            return hours + "h " + mins + "m";
        }
        return mins + "m";
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return args.length == 1 ? List.of("list") : List.of();
    }
}
