package io.github.drizefrize0.vetocore.town;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import io.github.drizefrize0.vetocore.bot.BotNotifier;
import io.github.drizefrize0.vetocore.economy.Money;
import io.github.drizefrize0.vetocore.stats.StatsService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Runs the {@link Town} on a real server: ticks it every 30 seconds, saves it to town.json, and turns what happens
 * into chat broadcasts, Discord posts (bot events "town_..."), console commands and mayor pay.
 */
public final class TownService {

    public static final TextColor GOLD = TextColor.color(0xFFD54F);
    public static final TextColor ICE = TextColor.color(0xBFE9FF);

    /** Settings that only the server side needs. */
    public record Extras(List<String> onElect, List<String> onLeave, Duration announceCooldown, Duration weatherCooldown,
                         String mansion) {
    }

    private final Plugin plugin;
    private final Town town;
    private final BotNotifier bot;
    private final StatsService stats;
    private final Supplier<Extras> extras;
    private final Path file;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().serializeNulls().create();
    private final Object fileLock = new Object();
    private volatile Set<String> effects = Set.of();
    private Money money;

    public TownService(Plugin plugin, BotNotifier bot, StatsService stats, Supplier<Town.Settings> settings, Supplier<Extras> extras) {
        this.plugin = plugin;
        this.bot = bot;
        this.stats = stats;
        this.extras = extras;
        this.file = plugin.getDataFolder().toPath().resolve("town.json");
        this.town = new Town(load(), settings, new java.security.SecureRandom());
        this.effects = town.activeEffects();
    }

    public Town town() {
        return town;
    }

    public Extras extras() {
        return extras.get();
    }

    /** Built-in effects of the rules in force right now. Cheap: read on every block break. */
    public Set<String> effects() {
        return effects;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            try {
                handle(town.tick(Instant.now()));
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Town tick failed", e);
            }
        }, 20L * 10, 20L * 30);
    }

    public Town.Citizen citizen(Player player) {
        long minutes = player.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20 / 60;
        return new Town.Citizen(player.getUniqueId().toString(), player.getName(), minutes);
    }

    /** For Discord: playtime comes from the stats file (saved every few minutes). Any thread. */
    public Town.Citizen citizen(UUID uuid, String name) {
        Player online = Bukkit.getPlayer(uuid);
        long minutes = stats.of(uuid).playtimeMinutes();
        return new Town.Citizen(uuid.toString(), online != null ? online.getName() : name, minutes);
    }

    /** Sends the outcome's message to the player and runs what it caused. */
    public void reply(org.bukkit.command.CommandSender to, Town.Outcome outcome) {
        if (!outcome.message().isEmpty()) {
            to.sendMessage(Component.text(outcome.message(), outcome.ok() ? NamedTextColor.GREEN : NamedTextColor.RED));
        }
        after(outcome);
    }

    /** Saves and announces an outcome. Any thread. */
    public void after(Town.Outcome outcome) {
        save();
        handle(outcome.happenings());
    }

    /** Announces and acts on happenings. Any thread: the work moves to the main thread. */
    public void handle(List<Happening> list) {
        if (!Bukkit.isPrimaryThread()) {
            Bukkit.getScheduler().runTask(plugin, () -> handle(list));
            return;
        }
        effects = town.activeEffects();
        if (list.isEmpty()) {
            return;
        }
        for (Happening h : list) {
            try {
                act(h);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Town: could not handle " + h.type(), e);
            }
        }
        save();
    }

    private void act(Happening h) {
        Map<String, Object> d = h.data();
        Map<String, Object> pub = new LinkedHashMap<>();
        d.forEach((k, v) -> {
            if (!k.startsWith("_")) {
                pub.put(k, v);
            }
        });
        bot.send("town_" + h.type().key(), pub);
        Object commands = d.get("_commands");
        if (commands instanceof List<?> cmds) {
            cmds.forEach(c -> console(String.valueOf(c), null));
        }
        Extras x = extras.get();
        switch (h.type()) {
            case MAYOR_ELECTED -> x.onElect().forEach(c -> console(c, str(d, "name")));
            case MAYOR_LEFT -> x.onLeave().forEach(c -> console(c, str(d, "name")));
            case PAY -> pay(UUID.fromString(str(d, "uuid")), ((Number) d.get("amount")).longValue(), "Mayor's daily pay");
            case SUGGESTION_NEW -> staff(Component.text("[Town] New rule idea #" + d.get("id") + " by " + d.get("by") + ": "
                    + d.get("name") + " - " + d.get("description") + " ", ICE)
                    .append(button("[Approve good]", "/mayor admin approve " + d.get("id") + " good"))
                    .append(Component.space())
                    .append(button("[Approve bad]", "/mayor admin approve " + d.get("id") + " bad"))
                    .append(Component.space())
                    .append(button("[Reject]", "/mayor admin reject " + d.get("id"))));
            case SUGGESTION_REJECTED -> {
                Player author = Bukkit.getPlayerExact(str(d, "by"));
                if (author != null) {
                    author.sendMessage(Component.text("Staff turned down your rule idea \"" + d.get("name") + "\".", NamedTextColor.GRAY));
                }
            }
            default -> {
            }
        }
        Component line = TownText.broadcast(h);
        if (line != null) {
            Bukkit.getServer().sendMessage(TownText.PREFIX.append(line));
        }
    }

    /** Pays the mayor their share of an auction sale. Main thread. */
    public void auctionSale(long price) {
        int tax = town.taxPercent();
        TownState.Mayor mayor = town.state().mayor;
        if (tax <= 0 || mayor == null || effects.contains(RuleEffects.TAX_FREE_AH)) {
            return;
        }
        long share = price * tax / 100;
        if (share > 0) {
            pay(UUID.fromString(mayor.uuid), share, null);
        }
    }

    /** Pays the mayor a share of something (house rent). Nothing happens while there is no mayor. Main thread. */
    public void payMayor(long amount, String why) {
        TownState.Mayor mayor = town.state().mayor;
        if (amount > 0 && mayor != null) {
            pay(UUID.fromString(mayor.uuid), amount, why);
        }
    }

    private void pay(UUID uuid, long amount, String why) {
        if (money == null) {
            money = Money.find();
        }
        OfflinePlayer player = Bukkit.getOfflinePlayer(uuid);
        if (money == null || !money.give(player, amount)) {
            plugin.getLogger().warning("Town: could not pay $" + amount + " to " + player.getName() + " (no economy?)");
            return;
        }
        Player online = player.getPlayer();
        if (online != null && why != null) {
            online.sendMessage(Component.text("💰 " + why + ": +$" + amount, GOLD));
        }
    }

    private void console(String command, String player) {
        String c = player == null ? command : command.replace("%player%", player);
        if (c.isBlank()) {
            return;
        }
        try {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c.startsWith("/") ? c.substring(1) : c);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Town: command failed: " + c, e);
        }
    }

    private static void staff(Component message) {
        Bukkit.getOnlinePlayers().stream().filter(p -> p.hasPermission("vetocore.veto.admin"))
                .forEach(p -> p.sendMessage(TownText.PREFIX.append(message)));
    }

    static Component button(String label, String command) {
        return Component.text(label, GOLD, TextDecoration.BOLD).clickEvent(ClickEvent.runCommand(command));
    }

    private static String str(Map<String, Object> d, String key) {
        return String.valueOf(d.get(key));
    }

    // ---- town.json ------------------------------------------------------------------------------

    private TownState load() {
        if (!Files.exists(file)) {
            return new TownState();
        }
        try {
            TownState state = gson.fromJson(Files.readString(file, StandardCharsets.UTF_8), TownState.class);
            return state == null ? new TownState() : state;
        } catch (IOException | JsonParseException e) {
            plugin.getLogger().log(Level.SEVERE, "town.json is broken. Starting the town fresh; the old file is kept as town.json.broken", e);
            try {
                Files.copy(file, file.resolveSibling("town.json.broken"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
                // nothing else to do
            }
            return new TownState();
        }
    }

    /** Writes town.json (via a temp file, so a crash mid-write can't corrupt it). Any thread. */
    public void save() {
        String json;
        synchronized (town) {
            json = gson.toJson(town.state());
        }
        synchronized (fileLock) {
            try {
                Path tmp = file.resolveSibling("town.json.tmp");
                Files.writeString(tmp, json, StandardCharsets.UTF_8);
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Could not save town.json", e);
            }
        }
    }

    // ---- Placeholders (spawn notice board, TAB) -------------------------------------------------

    /** %vetocore_mayor%, %vetocore_vetoes_left%, %vetocore_election_when%, %vetocore_rule_active%, %vetocore_rule_next%. */
    public String placeholder(String key) {
        Instant now = Instant.now();
        switch (key) {
            case "mayor" -> {
                TownState.Mayor m = town.state().mayor;
                return m == null ? "None" : m.name;
            }
            case "vetoes_left" -> {
                return Integer.toString(town.vetoesLeft());
            }
            case "election_when" -> {
                Map<String, Object> e = electionInfo(now);
                return String.valueOf(e.get("text"));
            }
            case "rule_active" -> {
                return town.rules().stream().filter(r -> "active".equals(r.status)).reduce((a, b) -> b).map(r -> r.name).orElse("-");
            }
            case "rule_next" -> {
                return town.rules().stream().filter(r -> "upcoming".equals(r.status)).reduce((a, b) -> b).map(r -> r.name).orElse("-");
            }
            case "rules_active" -> {
                return Long.toString(town.rules().stream().filter(r -> "active".equals(r.status)).count());
            }
            default -> {
                return null;
            }
        }
    }

    Map<String, Object> electionInfo(Instant now) {
        Map<String, Object> snap = town.snapshot(now, false);
        @SuppressWarnings("unchecked")
        Map<String, Object> e = (Map<String, Object>) snap.get("election");
        String phase = String.valueOf(e.get("phase"));
        String left = TownCalendar.left(Instant.ofEpochMilli(((Number) e.get("endsAt")).longValue()), now);
        Map<String, Object> out = new LinkedHashMap<>(e);
        out.put("text", switch (phase) {
            case "signatures" -> "Nominations: " + left + " left";
            case "voting" -> "Voting: " + left + " left";
            default -> "Election in " + left;
        });
        return out;
    }
}
