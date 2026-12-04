package io.github.drizefrize0.vetocore.guard;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;

/** /alts <player>: staff see every account that has shared an IP with that player. */
public final class AltsCommand implements CommandExecutor {

    private final Plugin plugin;
    private final GuardStore store;

    public AltsCommand(Plugin plugin, GuardStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1 || !args[0].matches("[A-Za-z0-9_]{1,16}")) {
            sender.sendMessage(Component.text("Usage: /alts <player>", NamedTextColor.RED));
            return true;
        }
        String name = args[0];
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                Optional<UUID> uuid = store.findByName(name);
                if (uuid.isEmpty()) {
                    reply(sender, Component.text(name + " has never joined.", NamedTextColor.GRAY));
                    return;
                }
                List<GuardStore.Account> alts = store.altsOf(uuid.get());
                if (alts.isEmpty()) {
                    reply(sender, Component.text(name + ": no other accounts on the same IPs.", NamedTextColor.GREEN));
                    return;
                }
                Component message = Component.text(name + " shares an IP with " + alts.size() + " account(s):",
                        NamedTextColor.GOLD);
                Instant now = Instant.now();
                for (GuardStore.Account alt : alts) {
                    long days = Duration.between(alt.lastSeen(), now).toDays();
                    message = message.append(Component.newline())
                            .append(Component.text(" - " + GuardListener.describe(alt),
                                    GuardListener.isBanned(alt) ? NamedTextColor.RED : NamedTextColor.YELLOW))
                            .append(Component.text("  last seen " + (days == 0 ? "today" : days + "d ago"),
                                    NamedTextColor.GRAY));
                }
                reply(sender, message);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "/alts failed", e);
                reply(sender, Component.text("Couldn't read the database. Check the console.", NamedTextColor.RED));
            }
        });
        return true;
    }

    private void reply(CommandSender sender, Component message) {
        Bukkit.getScheduler().runTask(plugin, () -> sender.sendMessage(message));
    }
}
