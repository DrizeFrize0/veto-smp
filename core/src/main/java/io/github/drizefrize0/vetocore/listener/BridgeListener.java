package io.github.drizefrize0.vetocore.listener;

import io.github.drizefrize0.vetocore.bot.BotNotifier;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.HashMap;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Sends chat, joins, leaves and deaths to the Discord bot for the chat bridge. */
public final class BridgeListener implements Listener {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private final BotNotifier bot;

    public BridgeListener(BotNotifier bot) {
        this.bot = bot;
    }

    // MONITOR + ignoreCancelled: messages blocked by mutes or the login plugin never reach Discord.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        bot.send("chat", Map.of(
                "name", event.getPlayer().getName(),
                "uuid", event.getPlayer().getUniqueId().toString(),
                "message", PLAIN.serialize(event.message())));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        bot.send("join", playerData(event.getPlayer()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        // The leaving player still counts as online here.
        Map<String, Object> data = playerData(event.getPlayer());
        data.put("online", Bukkit.getOnlinePlayers().size() - 1);
        bot.send("quit", data);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        Component deathMessage = event.deathMessage();
        if (deathMessage == null) {
            return;
        }
        bot.send("death", Map.of(
                "name", event.getPlayer().getName(),
                "uuid", event.getPlayer().getUniqueId().toString(),
                "message", PLAIN.serialize(deathMessage)));
    }

    private static Map<String, Object> playerData(Player player) {
        Map<String, Object> data = new HashMap<>();
        data.put("name", player.getName());
        data.put("uuid", player.getUniqueId().toString());
        data.put("online", Bukkit.getOnlinePlayers().size());
        return data;
    }
}
