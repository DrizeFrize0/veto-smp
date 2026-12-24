package io.github.drizefrize0.vetocore.menu;

import java.util.List;
import java.util.function.BooleanSupplier;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** /menu: one place for everything. Each item just runs the normal command, so permissions still apply. */
public final class HubMenu implements CommandExecutor {

    private final BooleanSupplier packBackgrounds;

    public HubMenu(BooleanSupplier packBackgrounds) {
        this.packBackgrounds = packBackgrounds;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Players only.");
            return true;
        }
        Menu menu = new Menu(3, "Veto SMP", packBackgrounds.getAsBoolean());
        item(menu, 10, Material.WRITABLE_BOOK, "Quests", "Daily and weekly quests, login streak", "quests");
        item(menu, 11, Material.EXPERIENCE_BOTTLE, "Your rank", "Playtime and the next rank", "rank");
        item(menu, 12, Material.ENCHANTED_BOOK, "Guide", "How everything works", "guide");
        item(menu, 13, Material.COMPASS, "Spawn", "Back to the Frozen Rotunda", "spawn");
        item(menu, 14, Material.EMERALD, "Vote", "Vote daily: $250 + 100 claim blocks", "vote");
        item(menu, 15, Material.CLOCK, "Next event", "Weekly events, Saturday 7 PM Amman", "event");
        item(menu, 16, Material.SKELETON_SKULL, "Bounties", "Most wanted players", "bounty list");
        item(menu, 19, Material.GOLD_INGOT, "Auction house", "Buy and sell with everyone", "ah");
        item(menu, 21, Material.BELL, "Town hall", "The mayor, the election and this month's rules", "mayor");
        item(menu, 22, Material.RED_BED, "Buy a home", "One more home than your rank gives", "buyhome");
        item(menu, 20, Material.OAK_DOOR, "Spawn houses", "Rent a house at spawn and decorate it", "house");
        item(menu, 23, Material.ENDER_CHEST, "Crates", "Open your vote and event keys", "crates");
        item(menu, 25, Material.BLAZE_POWDER, "Cosmetics", "Trails, name colours, tags, hats", "cosmetics");
        menu.open(player);
        return true;
    }

    private static void item(Menu menu, int slot, Material material, String name, String lore, String command) {
        menu.set(slot, material, name, List.of(lore, "", "Click or type /" + command), p -> {
            p.closeInventory();
            p.performCommand(command);
        });
    }
}
