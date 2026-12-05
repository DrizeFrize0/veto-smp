package io.github.drizefrize0.vetocore.vote;

import io.github.drizefrize0.vetocore.command.VetoCommand;
import io.github.drizefrize0.vetocore.events.EventSchedule;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/**
 * Runs the weekly Veto Vote by itself: opens one on the open day with options from the pool, and
 * closes it right after the Saturday event so the result drops while everyone is still online.
 * Staff can still /veto start and /veto end by hand; a vote they open closes the same way.
 */
public final class VoteAutomation {

    private final Plugin plugin;
    private final VoteManager votes;
    private final Supplier<EventSchedule> schedule;
    private final Supplier<VoteTimer.Settings> settings;
    private final Clock clock;

    public VoteAutomation(Plugin plugin, VoteManager votes, Supplier<EventSchedule> schedule,
                          Supplier<VoteTimer.Settings> settings, Clock clock) {
        this.plugin = plugin;
        this.votes = votes;
        this.schedule = schedule;
        this.settings = settings;
        this.clock = clock;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L * 20, 20L * 60);
    }

    private void tick() {
        VoteTimer.Settings s = settings.get();
        EventSchedule events = schedule.get();
        if (s == null || !s.auto() || events == null) {
            return;
        }
        Instant now = clock.instant();
        Instant opened = votes.opened();
        if (opened != null) {
            if (VoteTimer.closeDue(events, opened, s.closeAfter(), now)) {
                Optional<VetoVote> ended = votes.end();
                ended.ifPresent(v -> {
                    String winner = VetoCommand.announceResult(v);
                    plugin.getLogger().info("Veto Vote closed by itself: " + winner);
                    Bukkit.broadcast(Component.text("Staff: switch on \"" + winner + "\" for the week.", NamedTextColor.GRAY),
                            "vetocore.veto.admin");
                });
            }
            return;
        }
        Instant lastOpen = VoteTimer.lastOpen(now, events.zone(), s.openDay(), s.openTime());
        if (!VoteTimer.openDue(now, lastOpen, votes.lastAutoOpen())) {
            return;
        }
        List<String> options = VoteTimer.pick(s.pool(), s.options(), lastOpen.toEpochMilli());
        if (options.isEmpty()) {
            plugin.getLogger().warning("veto-vote.pool needs at least 2 options for the automatic vote.");
            return;
        }
        try {
            votes.start(options, true);
            VetoCommand.announceOpen();
            plugin.getLogger().info("Veto Vote opened by itself: " + String.join(" | ", options));
        } catch (IllegalStateException | IllegalArgumentException e) {
            plugin.getLogger().warning("Could not open the automatic Veto Vote: " + e.getMessage());
        }
    }
}
