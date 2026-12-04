package io.github.drizefrize0.vetocore.guard;

import io.github.drizefrize0.vetocore.bot.BotNotifier;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.plugin.Plugin;

/**
 * Runs before a player is let in: blocks VPNs/proxies, and warns staff when an account shares an IP
 * with other accounts (especially banned ones). Never auto-bans alts: siblings share Wi-Fi.
 */
public final class GuardListener implements Listener {

    public static final String ALERT_PERMISSION = "vetocore.alerts";

    /** Settings read from config.yml (re-read on every login so /reload applies). */
    public record Settings(boolean vpnBlock, List<String> vpnBypass, String vpnMessage, boolean altAlerts) {
    }

    private final Plugin plugin;
    private final GuardStore store;
    private final VpnChecker vpn;
    private final BotNotifier bot;
    private final Supplier<Settings> settings;
    private final Clock clock;

    public GuardListener(Plugin plugin, GuardStore store, VpnChecker vpn, BotNotifier bot,
                         Supplier<Settings> settings, Clock clock) {
        this.plugin = plugin;
        this.store = store;
        this.vpn = vpn;
        this.bot = bot;
        this.settings = settings;
        this.clock = clock;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return;
        }
        Settings s = settings.get();
        String name = event.getName();
        String ip = event.getAddress().getHostAddress();
        boolean bypass = s.vpnBypass().stream().anyMatch(n -> n.equalsIgnoreCase(name));

        if (s.vpnBlock() && !bypass && !VpnChecker.isPrivate(event.getAddress())) {
            VpnChecker.Verdict verdict = vpn.check(ip);
            if (verdict.vpn()) {
                event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
                        Component.text(s.vpnMessage(), NamedTextColor.RED));
                String type = verdict.type().isEmpty() ? "VPN/proxy" : verdict.type();
                alert(name + " was blocked: joined through a " + type + ".");
                bot.send("guard", Map.of("kind", "vpn", "name", name, "detail", type));
                return;
            }
        }

        try {
            List<GuardStore.Account> others = store.record(event.getUniqueId(), name, ip, clock.instant());
            if (s.altAlerts() && !others.isEmpty()) {
                String list = others.stream().limit(8).map(GuardListener::describe).collect(Collectors.joining(", "));
                boolean banned = others.stream().anyMatch(GuardListener::isBanned);
                String text = name + " shares an IP with: " + list + (others.size() > 8 ? " +" + (others.size() - 8) : "");
                alert((banned ? "⚠ BANNED ALT? " : "") + text);
                bot.send("guard", Map.of("kind", banned ? "banned_alt" : "alt", "name", name, "detail", list));
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Could not record login for " + name, e);
        }
    }

    static String describe(GuardStore.Account account) {
        return account.name() + (isBanned(account) ? " (banned)" : "");
    }

    /** Vanilla ban list. EssentialsX /ban and /tempban use it too. */
    static boolean isBanned(GuardStore.Account account) {
        try {
            return Bukkit.getOfflinePlayer(account.uuid()).isBanned();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void alert(String text) {
        plugin.getLogger().info("[Guard] " + text);
        Component message = Component.text("[Guard] ", NamedTextColor.GOLD)
                .append(Component.text(text, NamedTextColor.YELLOW));
        Bukkit.getScheduler().runTask(plugin, () -> Bukkit.getOnlinePlayers().stream()
                .filter(p -> p.hasPermission(ALERT_PERMISSION))
                .forEach(p -> p.sendMessage(message)));
    }

}
