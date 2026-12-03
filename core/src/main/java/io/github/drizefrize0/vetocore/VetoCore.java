package io.github.drizefrize0.vetocore;

import io.github.drizefrize0.vetocore.api.ApiServer;
import io.github.drizefrize0.vetocore.bot.BotNotifier;
import io.github.drizefrize0.vetocore.command.LinkCommand;
import io.github.drizefrize0.vetocore.command.SeasonCommand;
import io.github.drizefrize0.vetocore.command.VetoCommand;
import io.github.drizefrize0.vetocore.founder.FounderListener;
import io.github.drizefrize0.vetocore.founder.FounderStore;
import io.github.drizefrize0.vetocore.founder.FounderWindow;
import io.github.drizefrize0.vetocore.link.LinkCodes;
import io.github.drizefrize0.vetocore.link.LinkService;
import io.github.drizefrize0.vetocore.link.LinkStore;
import io.github.drizefrize0.vetocore.listener.BridgeListener;
import io.github.drizefrize0.vetocore.season.SeasonInfo;
import io.github.drizefrize0.vetocore.stats.StatsService;
import io.github.drizefrize0.vetocore.vote.VoteManager;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Level;
import org.bukkit.command.CommandExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class VetoCore extends JavaPlugin {

    private LinkStore linkStore;
    private FounderStore founderStore;
    private ApiServer apiServer;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        FileConfiguration config = getConfig();
        String token = ensureApiToken(config);

        try {
            getDataFolder().mkdirs();
            linkStore = new LinkStore(getDataFolder().toPath().resolve("links.db"));
            founderStore = new FounderStore(getDataFolder().toPath().resolve("founders.db"));
        } catch (SQLException e) {
            getLogger().log(Level.SEVERE, "Could not open the VetoCore database. Disabling VetoCore.", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        int codeMinutes = Math.max(1, config.getInt("link.code-minutes", 5));
        BotNotifier bot = new BotNotifier(config.getString("bot.url", ""), token, getLogger());
        LinkCodes codes = new LinkCodes(Clock.systemUTC(), Duration.ofMinutes(codeMinutes));
        LinkService links = new LinkService(this, codes, linkStore, bot);

        register("link", new LinkCommand(this, links, codeMinutes));
        register("unlink", new LinkCommand(this, links, codeMinutes));
        register("season", new SeasonCommand(this::season));
        VoteManager voteManager = new VoteManager(this, bot);
        VetoCommand veto = new VetoCommand(voteManager);
        // Stats files live in the main world's folder. Read lazily so a renamed world still works.
        StatsService stats = new StatsService(
                () -> getServer().getWorlds().get(0).getWorldFolder().toPath().resolve("stats"),
                uuid -> getServer().getOfflinePlayer(uuid).getName());
        register("veto", veto);
        Objects.requireNonNull(getCommand("veto")).setTabCompleter(veto);
        getServer().getPluginManager().registerEvents(new BridgeListener(bot), this);
        getServer().getPluginManager().registerEvents(new FounderListener(this, founderStore, this::founderWindow,
                () -> getConfig().getStringList("founder.commands"), Clock.systemUTC()), this);

        if (config.getBoolean("api.enabled", true)) {
            String host = config.getString("api.host", "127.0.0.1");
            int port = config.getInt("api.port", 8765);
            try {
                apiServer = new ApiServer(this, links, voteManager, stats, founderStore, this::punishCommands,
                        host, port, token);
                apiServer.start();
                getLogger().info("Bot API listening on " + host + ":" + port);
            } catch (Exception e) {
                getLogger().log(Level.SEVERE, "Could not start the bot API on " + host + ":" + port, e);
            }
        }
        if (!bot.enabled()) {
            getLogger().info("bot.url is empty, so chat is not forwarded to Discord.");
        }
    }

    @Override
    public void onDisable() {
        if (apiServer != null) {
            apiServer.stop();
        }
        for (AutoCloseable store : new AutoCloseable[] {linkStore, founderStore}) {
            if (store == null) {
                continue;
            }
            try {
                store.close();
            } catch (Exception e) {
                getLogger().log(Level.WARNING, "Could not close a database cleanly", e);
            }
        }
    }

    /** Reads the season from config every time, so a /reload or config edit shows up straight away. */
    private SeasonInfo season() {
        FileConfiguration config = getConfig();
        int number = config.getInt("season.number", 1);
        String name = config.getString("season.name", "Season " + number);
        LocalDate end;
        try {
            end = LocalDate.parse(config.getString("season.end-date", "2027-04-15"));
        } catch (DateTimeParseException e) {
            getLogger().warning("season.end-date must look like 2027-04-15. Using 2027-04-15.");
            end = LocalDate.of(2027, 4, 15);
        }
        return new SeasonInfo(number, name, end);
    }

    /** Console commands for punishments sent from Discord. Read every time so config edits apply on /reload. */
    private Map<String, String> punishCommands() {
        Map<String, String> commands = new HashMap<>();
        ConfigurationSection section = getConfig().getConfigurationSection("punish.commands");
        if (getConfig().getBoolean("punish.enabled", true) && section != null) {
            for (String key : section.getKeys(false)) {
                commands.put(key, section.getString(key, ""));
            }
        }
        return commands;
    }

    /** Players who join before founder.until get the Founder tag. */
    private FounderWindow founderWindow() {
        FileConfiguration config = getConfig();
        Instant until;
        try {
            until = OffsetDateTime.parse(config.getString("founder.until", "2027-01-16T23:59:59+03:00")).toInstant();
        } catch (DateTimeParseException e) {
            getLogger().warning("founder.until must look like 2027-01-16T23:59:59+03:00. Founder tags are off.");
            return new FounderWindow(false, null);
        }
        return new FounderWindow(config.getBoolean("founder.enabled", true), until);
    }

    /** The bot and the plugin share one secret. Make a strong one on first start. */
    private String ensureApiToken(FileConfiguration config) {
        String token = config.getString("api.token", "");
        if (token != null && token.length() >= 32) {
            return token;
        }
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        config.set("api.token", token);
        saveConfig();
        getLogger().info("Generated a new api.token in config.yml. Put the same value in the bot's .env.");
        return token;
    }

    private void register(String name, CommandExecutor executor) {
        Objects.requireNonNull(getCommand(name), "Command missing from plugin.yml: " + name).setExecutor(executor);
    }
}
