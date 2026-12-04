package io.github.drizefrize0.vetocore.anticheat;

import io.github.drizefrize0.vetocore.bot.BotNotifier;
import java.time.Clock;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.CommandExecutor;
import org.bukkit.entity.Player;

/**
 * Bridge from Vulcan to Discord. Vulcan runs these from the console (set up by configure.py):
 * <pre>
 *   vetoac alert  %player% %check% %type% %vl% %max-vl%    (every alert, via alerts.custom-commands)
 *   vetoac punish %player% %check% %type% %vl%             (a check's punishment-commands)
 * </pre>
 * Alerts are throttled per player + check and sent to the bot for the #anticheat channel.
 * Punishments run {@code anticheat.punish-command} (a tempban by default) and are always sent.
 */
public final class AntiCheatCommand implements CommandExecutor {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_.()\\-/ ]{1,40}");

    private final BotNotifier bot;
    private final AlertThrottle throttle;
    private final Supplier<String> punishCommand;
    private final Clock clock;
    private final java.util.logging.Logger logger;

    public AntiCheatCommand(BotNotifier bot, AlertThrottle throttle, Supplier<String> punishCommand, Clock clock,
                            java.util.logging.Logger logger) {
        this.bot = bot;
        this.throttle = throttle;
        this.punishCommand = punishCommand;
        this.clock = clock;
        this.logger = logger;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player) {
            sender.sendMessage("This command is for the anti-cheat (console) only.");
            return true;
        }
        if (args.length < 4 || !NAME.matcher(args[1]).matches()) {
            sender.sendMessage("Usage: vetoac <alert|punish> <player> <check> <type> [vl] [max-vl]");
            return true;
        }
        String mode = args[0].toLowerCase(Locale.ROOT);
        String player = args[1];
        String check = clean(args[2]);
        String type = clean(args[3]);
        int vl = number(args, 4);
        int maxVl = number(args, 5);

        Map<String, Object> data = new HashMap<>();
        data.put("name", player);
        data.put("check", check);
        data.put("type", type);
        data.put("vl", vl);
        data.put("maxVl", maxVl);
        Player online = Bukkit.getPlayerExact(player);
        if (online != null) {
            data.put("ping", online.getPing());
            data.put("client", String.valueOf(online.getClientBrandName()));
            data.put("uuid", online.getUniqueId().toString());
        }
        data.put("tps", Math.round(Bukkit.getTPS()[0] * 10) / 10.0);

        switch (mode) {
            case "alert" -> throttle.offer(player, check + type, clock.instant()).ifPresent(send -> {
                data.put("folded", send.folded());
                bot.send("anticheat_alert", data);
            });
            case "punish" -> {
                String template = punishCommand.get();
                String run = template == null ? "" : template
                        .replace("%player%", player).replace("%check%", check).replace("%type%", type).trim();
                if (!run.isEmpty()) {
                    logger.info("Anti-cheat punishment: " + run);
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), run.startsWith("/") ? run.substring(1) : run);
                }
                data.put("action", run);
                bot.send("anticheat_punish", data);
            }
            default -> sender.sendMessage("Unknown mode: " + mode);
        }
        return true;
    }

    /** Check names come from Vulcan, but they end up in a command and on Discord, so keep them plain. */
    static String clean(String value) {
        String joined = value.replace('_', ' ');
        return TOKEN.matcher(joined).matches() ? joined : joined.replaceAll("[^A-Za-z0-9_.()\\-/ ]", "");
    }

    private static int number(String[] args, int index) {
        if (args.length <= index) {
            return 0;
        }
        try {
            return (int) Math.round(Double.parseDouble(args[index].replaceAll("[^0-9.]", "")));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

}
