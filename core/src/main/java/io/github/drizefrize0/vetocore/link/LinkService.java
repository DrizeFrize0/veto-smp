package io.github.drizefrize0.vetocore.link;

import io.github.drizefrize0.vetocore.bot.BotNotifier;
import java.sql.SQLException;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** Glue between link codes, the saved links, the bot and the player in game. */
public final class LinkService {

    public enum Status { LINKED, INVALID_CODE, DISCORD_TAKEN }

    public record ConfirmResult(Status status, LinkStore.Link link) {
    }

    private final Plugin plugin;
    private final LinkCodes codes;
    private final LinkStore store;
    private final BotNotifier bot;
    private final java.util.function.Supplier<java.util.List<String>> rewardCommands;

    /** @param rewardCommands console commands run once per account on the first link (%player% = name) */
    public LinkService(Plugin plugin, LinkCodes codes, LinkStore store, BotNotifier bot,
                       java.util.function.Supplier<java.util.List<String>> rewardCommands) {
        this.plugin = plugin;
        this.codes = codes;
        this.store = store;
        this.bot = bot;
        this.rewardCommands = rewardCommands;
    }

    public LinkCodes codes() {
        return codes;
    }

    public Optional<LinkStore.Link> findByUuid(UUID uuid) throws SQLException {
        return store.findByUuid(uuid);
    }

    public Optional<LinkStore.Link> findByDiscord(String discordId) throws SQLException {
        return store.findByDiscord(discordId);
    }

    /** Called by the bot when someone pastes a code in Discord. Runs off the main thread. */
    public ConfirmResult confirm(String code, String discordId) throws SQLException {
        Optional<LinkCodes.Pending> pending = codes.consume(code);
        if (pending.isEmpty()) {
            return new ConfirmResult(Status.INVALID_CODE, null);
        }
        LinkCodes.Pending p = pending.get();
        LinkStore.Link link = new LinkStore.Link(p.uuid(), p.name(), discordId, System.currentTimeMillis());
        if (store.save(link) == LinkStore.SaveResult.DISCORD_TAKEN) {
            return new ConfirmResult(Status.DISCORD_TAKEN, null);
        }
        tell(p.uuid(), Component.text("Your account is now linked to Discord.", NamedTextColor.GREEN));
        plugin.getLogger().info(p.name() + " linked to Discord " + discordId);
        java.util.List<String> rewards = rewardCommands.get();
        if (!rewards.isEmpty() && p.name().matches("[A-Za-z0-9_]{1,16}") && store.claimReward(p.uuid(), discordId)) {
            String name = p.name();
            Bukkit.getScheduler().runTask(plugin, () -> {
                for (String template : rewards) {
                    try {
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), template.replace("%player%", name));
                    } catch (RuntimeException e) {
                        plugin.getLogger().warning("Link reward command failed: " + template + " (" + e.getMessage() + ")");
                    }
                }
                Player player = Bukkit.getPlayer(p.uuid());
                if (player != null) {
                    player.sendMessage(Component.text("\u2714 Link reward is in. Thanks for joining the Discord!", NamedTextColor.GREEN));
                }
            });
        }
        return new ConfirmResult(Status.LINKED, link);
    }

    public Optional<LinkStore.Link> unlinkPlayer(UUID uuid) throws SQLException {
        Optional<LinkStore.Link> removed = store.deleteByUuid(uuid);
        removed.ifPresent(this::announceUnlink);
        return removed;
    }

    public Optional<LinkStore.Link> unlinkDiscord(String discordId) throws SQLException {
        Optional<LinkStore.Link> removed = store.deleteByDiscord(discordId);
        removed.ifPresent(link -> {
            announceUnlink(link);
            tell(link.uuid(), Component.text("Your account was unlinked from Discord.", NamedTextColor.YELLOW));
        });
        return removed;
    }

    private void announceUnlink(LinkStore.Link link) {
        bot.send("unlink", Map.of("uuid", link.uuid().toString(), "name", link.name(), "discordId", link.discordId()));
    }

    private void tell(UUID uuid, Component message) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                player.sendMessage(message);
            }
        });
    }
}
