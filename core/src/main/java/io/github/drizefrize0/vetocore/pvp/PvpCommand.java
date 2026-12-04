package io.github.drizefrize0.vetocore.pvp;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** /pvp, /pvp on, /pvp off. Staff: /pvp <on|off> <player> (no cooldown). */
public final class PvpCommand implements TabExecutor {

    private final Plugin plugin;
    private final PvpRules rules;
    private final PvpStore store;
    private final Clock clock;

    public PvpCommand(Plugin plugin, PvpRules rules, PvpStore store, Clock clock) {
        this.plugin = plugin;
        this.rules = rules;
        this.store = store;
        this.clock = clock;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length >= 2 && sender.hasPermission("vetocore.pvp.admin")) {
            Player target = Bukkit.getPlayerExact(args[1]);
            Boolean on = parse(args[0]);
            if (target == null || on == null) {
                sender.sendMessage(Component.text("Usage: /pvp <on|off> <online player>", NamedTextColor.RED));
                return true;
            }
            rules.load(target.getUniqueId(), on);
            save(target.getUniqueId(), on);
            sender.sendMessage(Component.text(target.getName() + "'s PvP is now " + word(on) + ".", NamedTextColor.GREEN));
            target.sendMessage(Component.text("Staff set your PvP " + word(on) + ".", NamedTextColor.YELLOW));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Console: /pvp <on|off> <player>");
            return true;
        }
        UUID uuid = player.getUniqueId();
        Instant now = clock.instant();
        if (args.length == 0) {
            boolean on = rules.isOn(uuid);
            player.sendMessage(Component.text("Your PvP is " + word(on) + ". ", on ? NamedTextColor.RED : NamedTextColor.GREEN)
                    .append(Component.text("Use /pvp " + (on ? "off" : "on") + " to change it.", NamedTextColor.GRAY)));
            return true;
        }
        Boolean on = "toggle".equalsIgnoreCase(args[0]) ? !rules.isOn(uuid) : parse(args[0]);
        if (on == null) {
            player.sendMessage(Component.text("Usage: /pvp [on|off]", NamedTextColor.RED));
            return true;
        }
        switch (rules.set(uuid, on, now)) {
            case UNCHANGED -> player.sendMessage(Component.text("Your PvP is already " + word(on) + ".", NamedTextColor.GRAY));
            case IN_COMBAT -> player.sendMessage(Component.text("You can't turn PvP off in combat ("
                    + rules.tagSecondsLeft(uuid, now) + "s left).", NamedTextColor.RED));
            case COOLDOWN -> player.sendMessage(Component.text("You changed PvP recently. Try again in "
                    + rules.cooldownSecondsLeft(uuid, now) + "s.", NamedTextColor.RED));
            case CHANGED -> {
                save(uuid, on);
                player.sendMessage(on
                        ? Component.text("⚔ PvP ON. Other players with PvP on can attack you.", NamedTextColor.RED)
                        : Component.text("✔ PvP OFF. Nobody can hurt you, and you can't hurt anyone.", NamedTextColor.GREEN));
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            return List.of("on", "off", "toggle").stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        }
        if (args.length == 2 && sender.hasPermission("vetocore.pvp.admin")) {
            return null; // online player names
        }
        return List.of();
    }

    private void save(UUID uuid, boolean on) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                store.set(uuid, on);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not save PvP setting", e);
            }
        });
    }

    private static Boolean parse(String value) {
        return switch (value.toLowerCase(java.util.Locale.ROOT)) {
            case "on", "true", "enable" -> Boolean.TRUE;
            case "off", "false", "disable" -> Boolean.FALSE;
            default -> null;
        };
    }

    private static String word(boolean on) {
        return on ? "ON" : "OFF";
    }
}
