package io.github.drizefrize0.vetocore.share;

import io.github.drizefrize0.vetocore.menu.Menu;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.time.Clock;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.IntSupplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

/**
 * [item], [inv] and [ender] in chat: hover or click them in game, and the Discord bot draws a picture.
 * Also lights up your name when someone says it. What you share is a copy from that moment, only to look at.
 */
public final class ChatShare implements Listener, CommandExecutor {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final long KEEP_MS = 10 * 60_000;
    private static final long PING_EVERY_MS = 3_000;
    private static final int MAX_KEPT = 300;

    private record View(String title, ShareWords.Kind kind, ItemStack[] items, long until) {
    }

    private record Shared(Component text, Map<String, Object> json) {
    }

    private final Plugin plugin;
    private final IntSupplier cooldownSeconds;
    private final Clock clock;
    private final Map<String, View> views = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastShare = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastPing = new ConcurrentHashMap<>();
    private final Map<UUID, List<Map<String, Object>>> forBot = new ConcurrentHashMap<>();

    public ChatShare(Plugin plugin, IntSupplier cooldownSeconds, Clock clock) {
        this.plugin = plugin;
        this.cooldownSeconds = cooldownSeconds;
        this.clock = clock;
    }

    /** What the chat message being sent right now shares, for the Discord bot. Empties it. */
    public List<Map<String, Object>> take(UUID player) {
        List<Map<String, Object>> shares = forBot.remove(player);
        return shares == null ? List.of() : shares;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        forBot.remove(player.getUniqueId());
        String message = PLAIN.serialize(event.message());
        Map<ShareWords.Kind, Shared> shares = shares(player, message);
        boolean mentions = false;
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (!other.equals(player) && event.viewers().contains(other) && ShareWords.mention(other.getName()).matcher(message).find()) {
                mentions = true;
                ping(other);
            }
        }
        if (shares.isEmpty() && !mentions) {
            return; // leave normal chat exactly as it was
        }
        if (!shares.isEmpty()) {
            forBot.put(player.getUniqueId(), shares.values().stream().map(Shared::json).toList());
        }
        // Change the finished line, not the message: chat plugins that use old colour codes would drop hover and click.
        ChatRenderer inner = event.renderer();
        event.renderer((source, displayName, text, viewer) -> {
            Component line = inner.render(source, displayName, text, viewer);
            if (!shares.isEmpty()) {
                line = line.replaceText(TextReplacementConfig.builder().match(ShareWords.WORDS).replacement((match, original) -> {
                    Shared shared = shares.get(ShareWords.kind(match.group()));
                    return shared == null ? original : shared.text();
                }).build());
            }
            return viewer instanceof Player reader && !reader.equals(source) ? highlight(line, reader) : line;
        });
    }

    /** The line with the reader's own name in gold. */
    public static Component highlight(Component line, Player reader) {
        return line.replaceText(TextReplacementConfig.builder().match(ShareWords.mention(reader.getName()))
                .replacement((match, original) -> original.color(NamedTextColor.GOLD)).build());
    }

    /** A soft sound for someone whose name was said, at most every few seconds. Safe from any thread. */
    public void ping(Player player) {
        long now = clock.millis();
        Long last = lastPing.get(player.getUniqueId());
        if (last != null && now - last < PING_EVERY_MS) {
            return;
        }
        lastPing.put(player.getUniqueId(), now);
        Bukkit.getScheduler().runTask(plugin, () -> player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.2f));
    }

    private Map<ShareWords.Kind, Shared> shares(Player player, String message) {
        Set<ShareWords.Kind> wanted = ShareWords.find(message);
        if (wanted.isEmpty() || !player.hasPermission("vetocore.share")) {
            return Map.of();
        }
        long now = clock.millis();
        Long last = lastShare.get(player.getUniqueId());
        if (last != null && now - last < cooldownSeconds.getAsInt() * 1000L) {
            return Map.of();
        }
        try {
            // Chat runs on its own thread, but inventories belong to the main one.
            Map<ShareWords.Kind, Shared> shares = Bukkit.isPrimaryThread() ? copy(player, wanted, now)
                    : Bukkit.getScheduler().callSyncMethod(plugin, () -> copy(player, wanted, now)).get(1, TimeUnit.SECONDS);
            if (!shares.isEmpty()) {
                lastShare.put(player.getUniqueId(), now);
            }
            return shares;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Map.of();
        } catch (Exception e) {
            plugin.getLogger().warning("Could not share " + player.getName() + "'s items: " + e);
            return Map.of(); // the message still goes out, just with the plain word
        }
    }

    private Map<ShareWords.Kind, Shared> copy(Player player, Set<ShareWords.Kind> wanted, long now) {
        views.values().removeIf(v -> v.until() < now);
        if (views.size() >= MAX_KEPT) {
            views.clear();
        }
        Map<ShareWords.Kind, Shared> shares = new EnumMap<>(ShareWords.Kind.class);
        PlayerInventory inventory = player.getInventory();
        for (ShareWords.Kind kind : wanted) {
            switch (kind) {
                case ITEM -> {
                    ItemStack item = inventory.getItemInMainHand().clone();
                    if (item.isEmpty()) {
                        break; // empty hand: nothing to show
                    }
                    Component text = item.displayName();
                    if (item.getAmount() > 1) {
                        text = text.append(Component.text(" x" + item.getAmount(), NamedTextColor.GRAY));
                    }
                    shares.put(kind, new Shared(clickable(text, player.getName() + "'s item", kind, new ItemStack[] {item}, now),
                            Map.of("kind", "item", "item", ItemJson.full(item))));
                }
                case INV -> {
                    ItemStack[] items = clone(inventory.getContents()); // 0-8 hotbar, 9-35 bag, 36-39 boots to helmet, 40 off hand
                    shares.put(kind, container(player.getName() + "'s Inventory", kind, "inv", items, now));
                }
                case ENDER -> shares.put(kind, container(player.getName() + "'s Ender Chest", kind, "ender",
                        clone(player.getEnderChest().getContents()), now));
            }
        }
        return shares;
    }

    private Shared container(String title, ShareWords.Kind kind, String key, ItemStack[] items, long now) {
        Component text = Component.text("[" + title + "]", NamedTextColor.AQUA)
                .hoverEvent(HoverEvent.showText(Component.text("Click to look inside", NamedTextColor.GRAY)));
        return new Shared(clickable(text, title, kind, items, now), Map.of("kind", key, "slots", ItemJson.slots(items)));
    }

    private Component clickable(Component text, String title, ShareWords.Kind kind, ItemStack[] items, long now) {
        String id = UUID.randomUUID().toString().substring(0, 13);
        views.put(id, new View(title, kind, items, now + KEEP_MS));
        return text.clickEvent(ClickEvent.runCommand("/shared " + id));
    }

    private static ItemStack[] clone(ItemStack[] items) {
        ItemStack[] copy = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) {
            copy[i] = items[i] == null ? null : items[i].clone();
        }
        return copy;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can open this."));
            return true;
        }
        View view = args.length == 1 ? views.get(args[0]) : null;
        if (view == null || view.until() < clock.millis()) {
            player.sendMessage(Component.text(args.length == 0
                    ? "Type [item], [inv] or [ender] in chat to show yours."
                    : "That one is too old. Ask them to share it again.", NamedTextColor.GRAY));
            return true;
        }
        menu(view).open(player);
        return true;
    }

    /** A chest to look at. MenuListener blocks every click, so nothing can be taken. */
    private static Menu menu(View view) {
        ItemStack[] items = view.items();
        Menu menu = new Menu(switch (view.kind()) {
            case ITEM -> 1;
            case INV -> 6;
            case ENDER -> Math.max(1, Math.min(6, items.length / 9));
        }, view.title(), false);
        List<int[]> moves = new ArrayList<>(); // {from, to}
        switch (view.kind()) {
            case ITEM -> moves.add(new int[] {0, 4});
            case ENDER -> {
                for (int i = 0; i < Math.min(items.length, 54); i++) {
                    moves.add(new int[] {i, i});
                }
            }
            case INV -> {
                for (int i = 0; i < 4; i++) {
                    moves.add(new int[] {39 - i, i}); // helmet, chestplate, leggings, boots
                }
                moves.add(new int[] {40, 8});
                for (int i = 9; i < 36; i++) {
                    moves.add(new int[] {i, i + 9});
                }
                for (int i = 0; i < 9; i++) {
                    moves.add(new int[] {i, i + 45}); // hotbar at the bottom, like the real one
                }
            }
        }
        for (int[] move : moves) {
            if (move[0] < items.length && items[move[0]] != null) {
                menu.setItem(move[1], items[move[0]].clone(), null);
            }
        }
        return menu;
    }
}
