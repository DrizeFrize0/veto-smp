package io.github.drizefrize0.vetocore.command;

import io.github.drizefrize0.vetocore.link.LinkService;
import io.github.drizefrize0.vetocore.link.LinkStore;
import java.util.Optional;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

/** /link gives the player a code for Discord, /unlink removes their link. */
public final class LinkCommand implements CommandExecutor {

    private final Plugin plugin;
    private final LinkService links;
    private final int codeMinutes;

    public LinkCommand(Plugin plugin, LinkService links, int codeMinutes) {
        this.plugin = plugin;
        this.links = links;
        this.codeMinutes = codeMinutes;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can do that.", NamedTextColor.RED));
            return true;
        }
        // The database is touched off the main thread so a slow disk never lags the server.
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                if (command.getName().equalsIgnoreCase("unlink")) {
                    unlink(player);
                } else {
                    link(player);
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "/" + command.getName() + " failed for " + player.getName(), e);
                player.sendMessage(Component.text("Something went wrong. Try again in a minute.", NamedTextColor.RED));
            }
        });
        return true;
    }

    private void link(Player player) throws Exception {
        Optional<LinkStore.Link> existing = links.findByUuid(player.getUniqueId());
        if (existing.isPresent()) {
            player.sendMessage(Component.text("You're already linked to Discord. Use /unlink first to change it.",
                    NamedTextColor.YELLOW));
            return;
        }
        String code = links.codes().create(player.getUniqueId(), player.getName());
        Component codeText = Component.text(code, NamedTextColor.GOLD, TextDecoration.BOLD)
                .clickEvent(ClickEvent.copyToClipboard(code))
                .hoverEvent(HoverEvent.showText(Component.text("Click to copy")));
        player.sendMessage(Component.text()
                .append(Component.text("Your link code: ", NamedTextColor.GRAY))
                .append(codeText)
                .build());
        player.sendMessage(Component.text("In Discord, run /link " + code + ". It expires in "
                + codeMinutes + " minutes.", NamedTextColor.GRAY));
    }

    private void unlink(Player player) throws Exception {
        if (links.unlinkPlayer(player.getUniqueId()).isPresent()) {
            player.sendMessage(Component.text("Unlinked from Discord.", NamedTextColor.GREEN));
        } else {
            player.sendMessage(Component.text("You're not linked to Discord.", NamedTextColor.YELLOW));
        }
    }
}
