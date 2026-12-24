package io.github.drizefrize0.vetocore.hub;

import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Hidden presents around the hub. Right-click one to find it; find them all for the reward.
 * /presents shows your progress. Staff (console in hub-commands.txt): /presents add &lt;world&gt; &lt;x&gt; &lt;y&gt; &lt;z&gt;,
 * /presents clear. Locations live in config hunt.presents, found presents on the player.
 */
public final class PresentHunt implements Listener, CommandExecutor {

    private final JavaPlugin plugin;
    private final NamespacedKey foundKey;
    private final Supplier<List<String>> rewards;
    private final PresentHolograms holograms;

    public PresentHunt(JavaPlugin plugin, Supplier<List<String>> rewards) {
        this.plugin = plugin;
        this.rewards = rewards;
        this.foundKey = new NamespacedKey(plugin, "presents_found");
        this.holograms = new PresentHolograms(plugin, this::presents, (p, key) -> HuntRules.found(
                p.getPersistentDataContainer().get(foundKey, PersistentDataType.STRING)).contains(key));
    }

    /** Plugin off: take the floating text away. */
    public void stop() {
        holograms.stop();
    }

    private List<String> presents() {
        return plugin.getConfig().getStringList("hunt.presents");
    }

    @EventHandler(ignoreCancelled = false)
    public void onClick(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || event.getClickedBlock() == null) {
            return;
        }
        Block b = event.getClickedBlock();
        String key = HuntRules.key(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
        List<String> presents = presents();
        if (!presents.contains(key)) {
            return;
        }
        event.setCancelled(true);
        Player p = event.getPlayer();
        var data = p.getPersistentDataContainer();
        Set<String> found = HuntRules.found(data.get(foundKey, PersistentDataType.STRING));
        if (!found.add(key)) {
            p.sendMessage(Component.text("🎁 You already found this one. " + HuntRules.progress(found, presents)
                    + "/" + presents.size(), NamedTextColor.GRAY));
            return;
        }
        data.set(foundKey, PersistentDataType.STRING, HuntRules.store(found));
        int n = HuntRules.progress(found, presents);
        p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, b.getLocation().add(0.5, 1, 0.5), 20, 0.4, 0.4, 0.4);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
        holograms.pop(p, key, n, presents.size());
        if (n < presents.size()) {
            p.sendMessage(Component.text("🎁 You found a hidden present! " + n + "/" + presents.size(), NamedTextColor.GOLD));
            return;
        }
        p.sendMessage(Component.text("🎁 You found ALL " + presents.size() + " presents! Merry Christmas!", NamedTextColor.GOLD));
        Bukkit.broadcast(Component.text("🎁 " + p.getName() + " found every hidden present at spawn!", NamedTextColor.GOLD));
        for (String c : rewards.get()) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c.replace("%player%", p.getName()));
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        List<String> presents = presents();
        if (args.length == 5 && args[0].equalsIgnoreCase("add") && sender.hasPermission("vetocore.setup")) {
            try {
                String key = HuntRules.key(args[1], Integer.parseInt(args[2]), Integer.parseInt(args[3]), Integer.parseInt(args[4]));
                plugin.getConfig().set("hunt.presents", HuntRules.withAdded(presents, key));
                plugin.saveConfig();
                sender.sendMessage("Present added: " + key);
            } catch (NumberFormatException e) {
                sender.sendMessage("x y z must be whole numbers.");
            }
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("clear") && sender.hasPermission("vetocore.setup")) {
            plugin.getConfig().set("hunt.presents", List.of());
            plugin.saveConfig();
            sender.sendMessage("All hunt presents removed.");
            return true;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Usage: /presents add <world> <x> <y> <z> | clear");
            return true;
        }
        if (presents.isEmpty()) {
            p.sendMessage(Component.text("No presents are hidden right now.", NamedTextColor.GRAY));
            return true;
        }
        Set<String> found = HuntRules.found(p.getPersistentDataContainer().get(foundKey, PersistentDataType.STRING));
        p.sendMessage(Component.text("🎁 Hidden presents at spawn: " + HuntRules.progress(found, presents) + "/"
                + presents.size() + " found. Look high, low and inside things.", NamedTextColor.GOLD));
        return true;
    }
}
