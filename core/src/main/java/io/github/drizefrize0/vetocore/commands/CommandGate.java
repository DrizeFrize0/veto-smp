package io.github.drizefrize0.vetocore.commands;

import com.destroystokyo.paper.event.server.AsyncTabCompleteEvent;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Hides and blocks every command a player's rank has no use for (the lists are in commands.yml, the rules in
 * {@link CommandRules}). Many plugins register commands without a permission, so LuckPerms alone can't hide them.
 *
 * VetoCore's own commands don't need to be listed: whoever has the command's permission gets it.
 */
public final class CommandGate implements Listener {

    private final JavaPlugin plugin;
    private final Map<String, List<String>> builtIn;

    public CommandGate(JavaPlugin plugin) {
        this.plugin = plugin;
        this.builtIn = builtIn(plugin);
    }

    /** Once every plugin has its commands: name list entries that match nothing, so a typo can't hide in the config. */
    public void warnAboutUnknown() {
        List<String> unknown = rules().unknown(name -> map().getCommand(name) != null);
        if (!unknown.isEmpty()) {
            plugin.getLogger().warning("The command lists have names that aren't commands on this server: " + String.join(", ", unknown));
        }
    }

    // LOWEST: before any plugin reacts to the command.
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!mayRun(event.getPlayer(), CommandRules.label(event.getMessage()))) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(Component.text("Unknown command. Try ", NamedTextColor.RED)
                    .append(Component.text("/menu", NamedTextColor.AQUA)).append(Component.text(" or "))
                    .append(Component.text("/info commands", NamedTextColor.AQUA)));
        }
    }

    /** The command list the client gets when it joins or its rank changes. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSend(PlayerCommandSendEvent event) {
        Player player = event.getPlayer();
        if (off(player)) {
            return;
        }
        Set<String> entries = rules().entries(player::hasPermission);
        event.getCommands().removeIf(label -> !(own(player, label) && map().getCommand(label).getName().equals(label))
                && !CommandRules.shown(label, entries, this::fromPlugin));
    }

    /** Hacked clients can ask for the arguments of a command they can't see, or for the whole list. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onTab(AsyncTabCompleteEvent event) {
        if (!event.isCommand() || !(event.getSender() instanceof Player player) || off(player)) {
            return;
        }
        boolean namesOnly = event.getBuffer().indexOf(' ') < 0;
        if (namesOnly || !mayRun(player, CommandRules.label(event.getBuffer()))) {
            event.setCancelled(true);
        }
    }

    private boolean off(Player player) {
        return !plugin.getConfig().getBoolean("commands.filter", true) || player.hasPermission(CommandRules.ALL);
    }

    private boolean mayRun(Player player, String label) {
        if (off(player) || own(player, label)) {
            return true;
        }
        return CommandRules.runs(label, rules().entries(player::hasPermission), this::fromPlugin, this::sameCommand);
    }

    private boolean own(Player player, String label) {
        return !label.contains(":") && map().getCommand(label) instanceof PluginIdentifiableCommand c && c.getPlugin() == plugin
                && ((Command) c).testPermissionSilent(player);
    }

    private boolean fromPlugin(String pluginName, String label) {
        if (!(map().getCommand(label) instanceof PluginIdentifiableCommand c)) {
            return false;
        }
        Plugin owner = c.getPlugin();
        return owner != null && owner.getName().equalsIgnoreCase(pluginName);
    }

    private boolean sameCommand(String listed, String typed) {
        Command a = map().getCommand(listed);
        return a != null && a == map().getCommand(typed);
    }

    /** The lists in the jar plus the server's own additions ({@code commands.extra}). */
    private CommandRules rules() {
        Map<String, List<String>> lists = new LinkedHashMap<>(builtIn);
        ConfigurationSection extra = plugin.getConfig().getConfigurationSection("commands.extra");
        if (extra != null) {
            extra.getKeys(false).forEach(name -> lists.merge(name, extra.getStringList(name),
                    (ours, more) -> Stream.concat(ours.stream(), more.stream()).toList()));
        }
        return new CommandRules(lists);
    }

    private static Map<String, List<String>> builtIn(JavaPlugin plugin) {
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(
                new InputStreamReader(Objects.requireNonNull(plugin.getResource("commands.yml")), StandardCharsets.UTF_8));
        Map<String, List<String>> lists = new LinkedHashMap<>();
        yml.getKeys(false).forEach(name -> lists.put(name, yml.getStringList(name)));
        return lists;
    }

    private static CommandMap map() {
        return Bukkit.getCommandMap();
    }
}
