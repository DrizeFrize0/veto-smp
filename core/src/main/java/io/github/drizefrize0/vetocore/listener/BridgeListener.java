package io.github.drizefrize0.vetocore.listener;

import io.github.drizefrize0.vetocore.bot.BotNotifier;
import io.github.drizefrize0.vetocore.share.ChatShare;
import io.papermc.paper.advancement.AdvancementDisplay;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Sends chat, joins, leaves, deaths and advancements to the Discord bot for the chat bridge. */
public final class BridgeListener implements Listener {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private final BotNotifier bot;
    private final ChatShare share;

    public BridgeListener(BotNotifier bot, ChatShare share) {
        this.bot = bot;
        this.share = share;
    }

    // MONITOR + ignoreCancelled: messages blocked by mutes or the login plugin never reach Discord.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Map<String, Object> data = playerData(event.getPlayer());
        data.put("message", PLAIN.serialize(event.message()));
        List<Map<String, Object>> shares = share.take(event.getPlayer().getUniqueId());
        if (!shares.isEmpty()) {
            data.put("shares", shares);
        }
        bot.send("chat", data);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Map<String, Object> data = playerData(event.getPlayer());
        data.put("online", Bukkit.getOnlinePlayers().size());
        data.put("first", !event.getPlayer().hasPlayedBefore());
        bot.send("join", data);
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
        Map<String, Object> data = playerData(event.getPlayer());
        data.put("message", PLAIN.serialize(deathMessage));
        Player killer = event.getPlayer().getKiller();
        if (killer != null && !killer.equals(event.getPlayer())) {
            data.put("killer", killer.getName());
        }
        bot.send("death", data);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onAdvancement(PlayerAdvancementDoneEvent event) {
        AdvancementDisplay display = event.getAdvancement().getDisplay();
        // No message = the game doesn't announce it either (recipes, tab roots, or announcements turned off).
        if (display == null || event.message() == null) {
            return;
        }
        Map<String, Object> data = playerData(event.getPlayer());
        data.put("title", PLAIN.serialize(display.title()));
        data.put("description", PLAIN.serialize(display.description()));
        data.put("frame", display.frame().name());
        data.put("icon", display.icon().getType().getKey().toString());
        bot.send("advancement", data);
    }

    private static Map<String, Object> playerData(Player player) {
        Map<String, Object> data = new HashMap<>();
        data.put("name", player.getName());
        data.put("uuid", player.getUniqueId().toString());
        String skin = SkinTexture.id(player.getPlayerProfile().getTextures().getSkin());
        if (skin != null) {
            data.put("skin", skin);
        }
        return data;
    }
}
