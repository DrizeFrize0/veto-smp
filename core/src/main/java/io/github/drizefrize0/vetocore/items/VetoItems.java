package io.github.drizefrize0.vetocore.items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

/**
 * Veto's custom items: event trophies and keepsakes. Each is a normal paper item that the resource
 * pack draws with its own picture (the item_model component, Minecraft 1.21.4+). Without the pack it
 * looks like paper with a fancy name. /vitem give <player> <id> [amount] (staff and console).
 */
public final class VetoItems implements TabExecutor {

    public record Def(String id, String name, int colour, List<String> lore) {
    }

    public static final Map<String, Def> ITEMS = new LinkedHashMap<>();

    static {
        add(new Def("trophy_gold", "Gold Trophy", 0xFFD54F, List.of("First place at a Veto event")));
        add(new Def("trophy_silver", "Silver Trophy", 0xCFD8DC, List.of("Second place at a Veto event")));
        add(new Def("trophy_bronze", "Bronze Trophy", 0xD7895A, List.of("Third place at a Veto event")));
        add(new Def("snow_globe", "Veto Snow Globe", 0xBFE9FF, List.of("A keepsake from Season 1")));
        add(new Def("veto_medal", "Veto Medal", 0x4FC3F7, List.of("For helping make Veto better")));
    }

    private static void add(Def d) {
        ITEMS.put(d.id(), d);
    }

    private final NamespacedKey idKey;

    public VetoItems(Plugin plugin) {
        this.idKey = new NamespacedKey(plugin, "item");
    }

    public ItemStack create(Def def, int amount) {
        ItemStack item = new ItemStack(Material.PAPER, amount);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey("vetosmp", def.id()));
        meta.displayName(Component.text(def.name(), TextColor.color(def.colour()), TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));
        List<Component> lore = new ArrayList<>();
        for (String line : def.lore()) {
            lore.add(Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        }
        lore.add(Component.text("Veto SMP", NamedTextColor.DARK_AQUA).decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, def.id());
        item.setItemMeta(meta);
        return item;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (args.length < 3 || !args[0].equalsIgnoreCase("give")) {
            sender.sendMessage(Component.text("Use: /vitem give <player> <" + String.join("|", ITEMS.keySet()) + "> [amount]", NamedTextColor.RED));
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        Def def = ITEMS.get(args[2].toLowerCase(Locale.ROOT));
        int amount = 1;
        if (args.length >= 4) {
            try {
                amount = Math.max(1, Math.min(64, Integer.parseInt(args[3])));
            } catch (NumberFormatException ignored) {
                // keep 1
            }
        }
        if (target == null || def == null) {
            sender.sendMessage(Component.text("The player must be online, and the item one of: " + String.join(", ", ITEMS.keySet()), NamedTextColor.RED));
            return true;
        }
        target.getInventory().addItem(create(def, amount)).values().forEach(left -> target.getWorld().dropItem(target.getLocation(), left));
        target.sendMessage(Component.text("🏆 You got " + def.name() + "!", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("Gave " + target.getName() + " " + amount + "x " + def.id() + ".", NamedTextColor.GREEN));
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) {
            return List.of("give");
        }
        if (args.length == 2) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        }
        return args.length == 3 ? new ArrayList<>(ITEMS.keySet()) : List.of();
    }
}
