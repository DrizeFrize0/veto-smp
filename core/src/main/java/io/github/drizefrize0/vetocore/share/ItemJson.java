package io.github.drizefrize0.vetocore.share;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;

/** Describes an item for the Discord bot, which draws it. Only what the picture needs. */
final class ItemJson {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final int MAX_LORE = 20;
    private static final int MAX_LINE = 120;

    private ItemJson() {
    }

    /** Enough to draw the item in a slot, or null for an empty slot. */
    static Map<String, Object> slot(ItemStack item) {
        if (item == null || item.isEmpty()) {
            return null;
        }
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", item.getType().getKey().toString());
        json.put("name", name(item));
        json.put("count", item.getAmount());
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return json;
        }
        if (meta instanceof Damageable damageable && damageable.hasDamage()) {
            json.put("damage", damageable.getDamage());
            json.put("max", damageable.hasMaxDamage() ? damageable.getMaxDamage() : item.getType().getMaxDurability());
        }
        if (glints(item, meta)) {
            json.put("glint", true);
        }
        if (meta.hasItemModel() && meta.getItemModel() != null) {
            json.put("model", meta.getItemModel().toString());
        }
        Integer tint = tint(meta);
        if (tint != null) {
            json.put("tint", tint);
        }
        return json;
    }

    /** Everything the tooltip shows too: colour of the name, enchantments and lore. */
    static Map<String, Object> full(ItemStack item) {
        Map<String, Object> json = slot(item);
        if (json == null) {
            return null;
        }
        TextColor color = item.displayName().color(); // the item's rarity colour
        if (color != null) {
            json.put("color", color.value());
        }
        ItemMeta meta = item.getItemMeta();
        Map<Enchantment, Integer> enchants = new LinkedHashMap<>(item.getEnchantments());
        if (meta instanceof EnchantmentStorageMeta book) {
            enchants.putAll(book.getStoredEnchants());
        }
        List<Map<String, Object>> list = enchants.entrySet().stream()
                .sorted(Comparator.comparing(e -> e.getKey().getKey().toString()))
                .map(e -> Map.<String, Object>of(
                        "name", clip(PLAIN.serialize(e.getKey().displayName(e.getValue()))),
                        "curse", e.getKey().getKey().getKey().endsWith("_curse")))
                .toList();
        if (!list.isEmpty()) {
            json.put("enchants", list);
        }
        List<Component> lore = meta == null ? null : meta.lore();
        if (lore != null) {
            json.put("lore", lore.stream().limit(MAX_LORE).map(line -> clip(PLAIN.serialize(line))).toList());
        }
        return json;
    }

    static List<Map<String, Object>> slots(ItemStack[] items) {
        List<Map<String, Object>> list = new ArrayList<>(items.length);
        for (ItemStack item : items) {
            list.add(slot(item)); // null = empty, so every item keeps its place
        }
        return list;
    }

    /** The name players see. displayName() is "[Name]", and also covers renamed items and potions. */
    static String name(ItemStack item) {
        String name = PLAIN.serialize(item.displayName());
        return clip(name.length() > 2 && name.startsWith("[") && name.endsWith("]") ? name.substring(1, name.length() - 1) : name);
    }

    private static String clip(String text) {
        return text.length() <= MAX_LINE ? text : text.substring(0, MAX_LINE);
    }

    private static boolean glints(ItemStack item, ItemMeta meta) {
        if (meta.hasEnchantmentGlintOverride()) {
            return meta.getEnchantmentGlintOverride();
        }
        Material type = item.getType();
        return meta.hasEnchants() || type == Material.ENCHANTED_BOOK || type == Material.ENCHANTED_GOLDEN_APPLE
                || type == Material.NETHER_STAR || type == Material.EXPERIENCE_BOTTLE || type == Material.WRITTEN_BOOK;
    }

    private static Integer tint(ItemMeta meta) {
        Color color = null;
        if (meta instanceof LeatherArmorMeta leather) {
            color = leather.getColor();
        } else if (meta instanceof PotionMeta potion) {
            color = potion.getColor();
            if (color == null && potion.getBasePotionType() != null) {
                List<PotionEffect> effects = potion.getBasePotionType().getPotionEffects();
                color = effects.isEmpty() ? null : effects.get(0).getType().getColor();
            }
        }
        return color == null ? null : color.asRGB();
    }
}
