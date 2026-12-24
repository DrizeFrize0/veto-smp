package io.github.drizefrize0.vetocore.houses;

import java.util.logging.Level;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.plugin.Plugin;

/**
 * Chest shops (QuickShop-Hikari) in a house that empties: the chest goes without a normal block break, so QuickShop
 * has to be told, or the shop would stay in its list. QuickShop isn't a build dependency, so it's called by name.
 */
final class HouseShops {

    private static boolean warned;

    private HouseShops() {
    }

    static void remove(Plugin plugin, Block block) {
        Plugin quickShop = plugin.getServer().getPluginManager().getPlugin("QuickShop-Hikari");
        if (quickShop == null || !quickShop.isEnabled() || !(block.getState(false) instanceof Container)) {
            return;
        }
        try {
            ClassLoader loader = quickShop.getClass().getClassLoader();
            Object api = Class.forName("com.ghostchu.quickshop.api.QuickShopAPI", true, loader).getMethod("getInstance").invoke(null);
            Object manager = Class.forName("com.ghostchu.quickshop.api.QuickShopAPI", true, loader).getMethod("getShopManager").invoke(api);
            Class<?> managerType = Class.forName("com.ghostchu.quickshop.api.shop.ShopManager", true, loader);
            Object shop = managerType.getMethod("getShop", Location.class).invoke(manager, block.getLocation());
            if (shop != null) {
                managerType.getMethod("deleteShop", Class.forName("com.ghostchu.quickshop.api.shop.Shop", true, loader)).invoke(manager, shop);
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            if (!warned) {
                warned = true;
                plugin.getLogger().log(Level.WARNING, "Could not remove a chest shop from an emptied house", e);
            }
        }
    }
}
