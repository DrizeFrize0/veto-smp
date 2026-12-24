package io.github.drizefrize0.vetocore;

import io.github.drizefrize0.vetocore.api.ApiServer;
import io.github.drizefrize0.vetocore.bot.BotNotifier;
import io.github.drizefrize0.vetocore.command.LinkCommand;
import io.github.drizefrize0.vetocore.command.SeasonCommand;
import io.github.drizefrize0.vetocore.founder.FounderListener;
import io.github.drizefrize0.vetocore.founder.FounderStore;
import io.github.drizefrize0.vetocore.founder.FounderWindow;
import io.github.drizefrize0.vetocore.anticheat.AlertThrottle;
import io.github.drizefrize0.vetocore.anticheat.AntiCheatCommand;
import io.github.drizefrize0.vetocore.endgate.EndGate;
import io.github.drizefrize0.vetocore.events.EventAnnouncer;
import io.github.drizefrize0.vetocore.events.EventSchedule;
import io.github.drizefrize0.vetocore.guard.AltsCommand;
import io.github.drizefrize0.vetocore.auction.AuctionHouse;
import io.github.drizefrize0.vetocore.auction.AuctionRules;
import io.github.drizefrize0.vetocore.auction.AuctionStore;
import io.github.drizefrize0.vetocore.bounty.Bounties;
import io.github.drizefrize0.vetocore.crates.CrateRoll;
import io.github.drizefrize0.vetocore.crates.CrateStore;
import io.github.drizefrize0.vetocore.crates.Crates;
import io.github.drizefrize0.vetocore.cosmetics.CosmeticRules;
import io.github.drizefrize0.vetocore.cosmetics.CosmeticStore;
import io.github.drizefrize0.vetocore.cosmetics.Cosmetics;
import io.github.drizefrize0.vetocore.homes.ExtraHomes;
import io.github.drizefrize0.vetocore.homes.HomeRules;
import io.github.drizefrize0.vetocore.homes.HomeStore;
import io.github.drizefrize0.vetocore.items.VetoItems;
import io.github.drizefrize0.vetocore.bounty.BountyRules;
import io.github.drizefrize0.vetocore.bounty.BountyStore;
import io.github.drizefrize0.vetocore.guide.GuideCommand;
import io.github.drizefrize0.vetocore.menu.HubMenu;
import io.github.drizefrize0.vetocore.menu.MenuListener;
import io.github.drizefrize0.vetocore.quests.QuestDef;
import io.github.drizefrize0.vetocore.quests.QuestStore;
import io.github.drizefrize0.vetocore.quests.Quests;
import io.github.drizefrize0.vetocore.ranks.PlaytimeRanks;
import io.github.drizefrize0.vetocore.ranks.RankService;
import io.github.drizefrize0.vetocore.ranks.RankStore;
import io.github.drizefrize0.vetocore.ranks.RankSync;
import io.github.drizefrize0.vetocore.guard.GuardListener;
import io.github.drizefrize0.vetocore.guard.GuardStore;
import io.github.drizefrize0.vetocore.guard.VpnChecker;
import io.github.drizefrize0.vetocore.invite.InviteRules;
import io.github.drizefrize0.vetocore.invite.InviteStore;
import io.github.drizefrize0.vetocore.invite.Invites;
import io.github.drizefrize0.vetocore.pvp.PvpCommand;
import io.github.drizefrize0.vetocore.pvp.PvpListener;
import io.github.drizefrize0.vetocore.pvp.PvpRules;
import io.github.drizefrize0.vetocore.pvp.PvpStore;
import io.github.drizefrize0.vetocore.setup.WorldSetupCommand;
import io.github.drizefrize0.vetocore.warn.WarnCommand;
import io.github.drizefrize0.vetocore.warn.WarnStore;
import io.github.drizefrize0.vetocore.link.LinkCodes;
import io.github.drizefrize0.vetocore.link.LinkService;
import io.github.drizefrize0.vetocore.link.LinkStore;
import io.github.drizefrize0.vetocore.listener.BridgeListener;
import io.github.drizefrize0.vetocore.season.SeasonInfo;
import io.github.drizefrize0.vetocore.servervote.ServerVoteStore;
import io.github.drizefrize0.vetocore.servervote.ServerVotes;
import io.github.drizefrize0.vetocore.share.ChatShare;
import io.github.drizefrize0.vetocore.stats.StatsService;
import io.github.drizefrize0.vetocore.town.RuleEffects;
import io.github.drizefrize0.vetocore.town.Town;
import io.github.drizefrize0.vetocore.town.TownCalendar;
import io.github.drizefrize0.vetocore.town.TownCommands;
import io.github.drizefrize0.vetocore.town.TownRule;
import io.github.drizefrize0.vetocore.town.TownService;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.ArrayList;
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
    private PvpStore pvpStore;
    private GuardStore guardStore;
    private WarnStore warnStore;
    private ServerVoteStore serverVoteStore;
    private InviteStore inviteStore;
    private RankStore rankStore;
    private QuestStore questStore;
    private BountyStore bountyStore;
    private HomeStore homeStore;
    private CosmeticStore cosmeticStore;
    private AuctionStore auctionStore;
    private CrateStore crateStore;
    private Quests quests;
    private Bounties bounties;
    private io.github.drizefrize0.vetocore.leaderboard.Leaderboards leaderboards;
    private io.github.drizefrize0.vetocore.showcase.Showcase showcase;
    private io.github.drizefrize0.vetocore.clans.ClanStore clanStore;
    private io.github.drizefrize0.vetocore.clans.Clans clans;
    private ApiServer apiServer;
    private TownService town;
    private io.github.drizefrize0.vetocore.houses.HouseStore houseStore;
    private io.github.drizefrize0.vetocore.houses.Houses houses;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        upgradeConfig(getConfig());
        // Read the upgraded file back, so new defaults (like warn.escalation) apply on this start, not the next.
        reloadConfig();
        FileConfiguration config = getConfig();
        String token = ensureApiToken(config);

        try {
            getDataFolder().mkdirs();
            linkStore = new LinkStore(getDataFolder().toPath().resolve("links.db"));
            founderStore = new FounderStore(getDataFolder().toPath().resolve("founders.db"));
            warnStore = new WarnStore(getDataFolder().toPath().resolve("warns.db"));
            serverVoteStore = new ServerVoteStore(getDataFolder().toPath().resolve("votes.db"));
            inviteStore = new InviteStore(getDataFolder().toPath().resolve("invites.db"));
            rankStore = new RankStore(getDataFolder().toPath().resolve("ranks.db"));
            questStore = new QuestStore(getDataFolder().toPath().resolve("quests.db"));
            bountyStore = new BountyStore(getDataFolder().toPath().resolve("bounties.db"));
            auctionStore = new AuctionStore(getDataFolder().toPath().resolve("auction.db"));
            crateStore = new CrateStore(getDataFolder().toPath().resolve("crates.db"));
            homeStore = new HomeStore(getDataFolder().toPath().resolve("homes.db"));
            houseStore = new io.github.drizefrize0.vetocore.houses.HouseStore(getDataFolder().toPath().resolve("houses.db"));
            clanStore = new io.github.drizefrize0.vetocore.clans.ClanStore(getDataFolder().toPath().resolve("clans.db"));
            cosmeticStore = new CosmeticStore(getDataFolder().toPath().resolve("cosmetics.db"));
            pvpStore = new PvpStore(getDataFolder().toPath().resolve("pvp.db"));
            guardStore = new GuardStore(getDataFolder().toPath().resolve("guard.db"), ensureSecret(config, "guard.salt"));
        } catch (SQLException e) {
            getLogger().log(Level.SEVERE, "Could not open the VetoCore database. Disabling VetoCore.", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        int codeMinutes = Math.max(1, config.getInt("link.code-minutes", 5));
        BotNotifier bot = new BotNotifier(config.getString("bot.url", ""), token, getLogger());
        LinkCodes codes = new LinkCodes(Clock.systemUTC(), Duration.ofMinutes(codeMinutes));
        LinkService links = new LinkService(this, codes, linkStore, bot, () -> getConfig().getStringList("link.reward-commands"));

        register("link", new LinkCommand(this, links, codeMinutes));
        register("unlink", new LinkCommand(this, links, codeMinutes));
        register("season", new SeasonCommand(this::season));
        // Stats files live in the main world's folder: <world>/players/stats since 26.x, <world>/stats before.
        // Read lazily so a renamed world still works.
        StatsService stats = new StatsService(
                () -> {
                    java.nio.file.Path world = getServer().getWorlds().get(0).getWorldFolder().toPath();
                    java.nio.file.Path current = world.resolve("players").resolve("stats");
                    return java.nio.file.Files.isDirectory(current) ? current : world.resolve("stats");
                },
                uuid -> getServer().getOfflinePlayer(uuid).getName());
        // Spawn leaderboards (%vetocore_top_playtime_1% ...), refreshed every 2 minutes.
        leaderboards = new io.github.drizefrize0.vetocore.leaderboard.Leaderboards(stats,
                io.github.drizefrize0.vetocore.economy.Money::find);
        leaderboards.start(this);
        ChatShare share = new ChatShare(this, () -> getConfig().getInt("share.cooldown-seconds", 5), Clock.systemUTC());
        getServer().getPluginManager().registerEvents(share, this);
        register("shared", share);
        getServer().getPluginManager().registerEvents(new BridgeListener(bot, share), this);
        getServer().getPluginManager().registerEvents(new FounderListener(this, founderStore, this::founderWindow,
                () -> getConfig().getStringList("founder.commands"), Clock.systemUTC()), this);

        enablePvp(config);
        enableGuard(bot);
        enableWarnings(bot);
        enableServerVotes(bot);
        enableInvites(bot);
        enableRanks(bot);
        enableQuests();
        enableBounties();
        enableTown(bot, stats);
        enableShopsAndCrates();
        enableMoneySinks();
        register("vetoac", new AntiCheatCommand(bot,
                new AlertThrottle(Duration.ofSeconds(Math.max(5, config.getInt("anticheat.alert-window-seconds", 60)))),
                () -> getConfig().getBoolean("anticheat.punish", false) ? getConfig().getString("anticheat.punish-command", "") : "",
                Clock.systemUTC(), getLogger()));
        EventAnnouncer events = new EventAnnouncer(this, bot, this::eventSchedule,
                () -> getConfig().getString("events.meet-at", "Meet at /warp events."), Clock.systemUTC(),
                () -> {
                    if (getConfig().getBoolean("hub.event-fireworks", true)) {
                        io.github.drizefrize0.vetocore.hub.HubFireworks.show(this, hubCenter());
                    }
                });
        register("event", events);
        Objects.requireNonNull(getCommand("event")).setTabCompleter(events);
        // The guide book reads EssentialsX's info.txt, the same file as /info and Discord #guide.
        register("guide", new GuideCommand(() -> getDataFolder().toPath().getParent()
                .resolve(getConfig().getString("guide.file", "Essentials/info.txt"))));
        // Menus. Pack backgrounds only once the resource pack is live (menus.pack-backgrounds).
        getServer().getPluginManager().registerEvents(new MenuListener(), this);
        register("menu", new HubMenu(() -> getConfig().getBoolean("menus.pack-backgrounds", false)));
        io.github.drizefrize0.vetocore.admin.AdminMenu admin = new io.github.drizefrize0.vetocore.admin.AdminMenu(
                new io.github.drizefrize0.vetocore.admin.AdminLog(getDataFolder().toPath().resolve("admin-log.txt")), getLogger());
        register("admin", admin);
        Objects.requireNonNull(getCommand("admin")).setTabCompleter(admin);
        register("vetosetup", new WorldSetupCommand(this, () -> getConfig().getStringList("setup.world-commands"),
                () -> getDataFolder().toPath().resolve(getConfig().getString("setup.hub-file", "hub-commands.txt")),
                at -> {
                    getConfig().set("hub.center", at.getWorld().getName() + "," + at.getBlockX() + "," + at.getBlockY() + "," + at.getBlockZ());
                    saveConfig();
                    // After the hub's own commands: they define the "spawn" region that the houses sit on.
                    getServer().getScheduler().runTask(this, () -> {
                        if (houses != null) {
                            houses.refresh();
                        }
                    });
                },
                () -> io.github.drizefrize0.vetocore.hub.HubFireworks.show(this, hubCenter()),
                new io.github.drizefrize0.vetocore.setup.PatchPaster(this, this::hubCenter,
                        () -> houses == null ? (x, y, z) -> false : houses.rentedRooms()),
                new io.github.drizefrize0.vetocore.setup.HubBlender(this, this::hubCenter)));
        endGate = new EndGate(this, bot);
        enableHub();
        enableHouses();
        showcase = new io.github.drizefrize0.vetocore.showcase.Showcase(this, this::hubCenter, this::fillPlaceholders,
                () -> houses == null ? Map.of() : houses.boards());
        showcase.start();
        register("showcase", showcase);
        getServer().getPluginManager().registerEvents(endGate, this);
        register("endgate", endGate);
        Objects.requireNonNull(getCommand("endgate")).setTabCompleter(endGate);

        // Players only see and run the commands their rank needs.
        io.github.drizefrize0.vetocore.commands.CommandGate gate = new io.github.drizefrize0.vetocore.commands.CommandGate(this);
        getServer().getPluginManager().registerEvents(gate, this);
        getServer().getScheduler().runTask(this, gate::warnAboutUnknown); // after every plugin has started

        if (config.getBoolean("api.enabled", true)) {
            String host = config.getString("api.host", "127.0.0.1");
            int port = config.getInt("api.port", 8765);
            try {
                apiServer = new ApiServer(this, links, town, stats, founderStore,
                        new RankSync(rankStore, () -> getConfig().getStringList("ranks.discord-sync-groups")), share, this::punishCommands,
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
        if (pets != null) {
            pets.removeAll();
        }
        if (showcase != null) {
            showcase.stop();
        }
        if (hunt != null) {
            hunt.stop();
        }
        if (lounge != null) {
            lounge.stop();
        }
        if (quests != null) {
            quests.stop();
        }
        if (apiServer != null) {
            apiServer.stop();
        }
        for (AutoCloseable store : new AutoCloseable[] {linkStore, founderStore, pvpStore, guardStore, warnStore, serverVoteStore, inviteStore, rankStore, questStore, bountyStore, auctionStore, crateStore, homeStore, houseStore, cosmeticStore, clanStore}) {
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

    /** /pvp toggle + combat tag. Turn the whole thing off with pvp.enabled: false (e.g. to use PvPManager). */
    private void enablePvp(FileConfiguration config) {
        if (!config.getBoolean("pvp.enabled", true)) {
            getLogger().info("pvp.enabled is false: /pvp and combat tag are off.");
            return;
        }
        PvpRules rules = new PvpRules(
                config.getBoolean("pvp.default-on", false),
                Duration.ofSeconds(Math.max(0, config.getInt("pvp.toggle-cooldown-seconds", 300))),
                Duration.ofSeconds(Math.max(1, config.getInt("pvp.combat-tag-seconds", 15))));
        Clock clock = Clock.systemUTC();
        getServer().getPluginManager().registerEvents(new PvpListener(this, rules, pvpStore,
                () -> getConfig().getStringList("pvp.blocked-commands-in-combat"), clock), this);
        PvpCommand pvp = new PvpCommand(this, rules, pvpStore, clock);
        register("pvp", pvp);
        Objects.requireNonNull(getCommand("pvp")).setTabCompleter(pvp);
        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            // Static call into a separate class, so servers without PlaceholderAPI never load it.
            io.github.drizefrize0.vetocore.pvp.PvpPlaceholders.hook(rules, clock, getPluginMeta().getVersion(), this::placeholder);
            getLogger().info("PlaceholderAPI found: %vetocore_pvp%, %vetocore_combat%, %vetocore_event%, %vetocore_event_when%, %vetocore_season_days%, %vetocore_bounty%, %vetocore_holiday%, %vetocore_top_<board>_<n>%, %vetocore_mayor%, %vetocore_vetoes_left%, %vetocore_election_when%, %vetocore_rule_active%, %vetocore_rule_next%, %vetocore_rules_active% are ready.");
        }
    }

    /**
     * A config.yml from an older VetoCore keeps only the keys it had. Add every new key from the jar's
     * config.yml, so updating the plugin turns new features on with their defaults. Bukkit's
     * getConfigurationSection() also writes an empty section for a missing key, so an empty
     * warn.escalation (written by 0.5 on an upgraded server) is treated as missing too.
     */
    private void upgradeConfig(FileConfiguration config) {
        ConfigurationSection escalation = config.getConfigurationSection("warn.escalation");
        if (escalation != null && escalation.getKeys(false).isEmpty()) {
            config.set("warn.escalation", null);
        }
        // 0.3-0.4 shipped AdvancedBan commands. Swap any that were never edited for the new defaults.
        Map<String, String> oldDefaults = Map.of(
                "warn", "warn %player% %reason%",
                "kick", "kick %player% %reason%",
                "tempban", "tempban %player% %duration% %reason%",
                "ban", "ban %player% %reason%",
                "unban", "unban %player%");
        oldDefaults.forEach((action, old) -> {
            String path = "punish.commands." + action;
            if (old.equals(config.getString(path)) && config.getDefaults() != null) {
                config.set(path, config.getDefaults().getString(path));
                getLogger().info("Updated " + path + " to the new default: " + config.getString(path));
            }
        });
        // 0.7-0.18 paid inviters per friend. 0.19 pays milestones, so the money is capped without max-per-inviter
        // (a cap of 10 would also stop the invite race at 10).
        if (config.isSet("invites.inviter-commands")) {
            config.set("invites.inviter-commands", null);
            if (config.getInt("invites.max-per-inviter") == 10) {
                config.set("invites.max-per-inviter", 0);
            }
            getLogger().info("invites.inviter-commands is gone: inviters are now paid by invites.milestones.");
        }
        // 0.21 added the Head Manager and media ranks. copyDefaults never touches a list that's already there.
        String syncGroups = "ranks.discord-sync-groups";
        if (config.getDefaults() != null && List.of("admin", "dev", "srmod", "mod", "trialmod", "helper", "builder",
                "creator", "booster").equals(config.getStringList(syncGroups))) {
            config.set(syncGroups, config.getDefaults().getStringList(syncGroups));
            getLogger().info("Updated " + syncGroups + " with the new staff ranks.");
        }
        config.options().copyDefaults(true);
        saveConfig();
    }

    /** /warn, /warnings, /unwarn with automatic tempbans at set counts. */
    private void enableWarnings(BotNotifier bot) {
        WarnCommand warn = new WarnCommand(this, warnStore, bot, () -> {
            FileConfiguration c = getConfig();
            Map<Integer, String> steps = new HashMap<>();
            ConfigurationSection section = c.getConfigurationSection("warn.escalation");
            if (section != null) {
                for (String key : section.getKeys(false)) {
                    try {
                        steps.put(Integer.parseInt(key), section.getString(key, ""));
                    } catch (NumberFormatException e) {
                        getLogger().warning("warn.escalation keys must be numbers, skipped: " + key);
                    }
                }
            }
            return new WarnCommand.Settings(Math.max(1, c.getInt("warn.count-days", 30)), steps);
        }, Clock.systemUTC());
        for (String name : List.of("warn", "warnings", "unwarn")) {
            register(name, warn);
            Objects.requireNonNull(getCommand(name)).setTabCompleter(warn);
        }
        getServer().getPluginManager().registerEvents(warn, this);
    }

    /** Server-list votes (NuVotifier): rewards, /vote links, /topvoters, monthly top voter. */
    private void enableServerVotes(BotNotifier bot) {
        ServerVotes votes = new ServerVotes(this, serverVoteStore, bot, this::serverVoteSettings, Clock.systemUTC());
        register("vote", votes);
        register("topvoters", votes);
        votes.start();
    }

    /** Playtime ranks (Settler, Explorer, Veteran, Legend) and /rank. Off with ranks.enabled: false. */
    private void enableRanks(BotNotifier bot) {
        RankService ranks = new RankService(this, rankStore, bot, this::playtimeRanks, Clock.systemUTC());
        register("rank", ranks);
        if (!getConfig().getBoolean("ranks.enabled", true)) {
            getLogger().info("ranks.enabled is false: playtime ranks are not given.");
            return;
        }
        getServer().getPluginManager().registerEvents(ranks, this);
        ranks.start(getConfig().getInt("ranks.check-minutes", 5));
    }

    /** Daily + weekly quests and login streaks, /quests. */
    private void enableQuests() {
        quests = new Quests(this, questStore, this::questSettings);
        register("quests", quests);
        getServer().getPluginManager().registerEvents(quests, this);
        quests.start();
    }

    private Quests.Settings questSettings() {
        FileConfiguration c = getConfig();
        java.time.ZoneId zone;
        try {
            zone = java.time.ZoneId.of(c.getString("quests.zone", "Asia/Amman"));
        } catch (java.time.DateTimeException e) {
            zone = java.time.ZoneId.of("Asia/Amman");
        }
        return new Quests.Settings(c.getBoolean("quests.enabled", true), zone, Math.max(1, c.getInt("quests.daily-count", 3)),
                questList("quests.daily"), questList("quests.weekly"),
                c.getIntegerList("quests.streak.rewards"), c.getStringList("quests.streak.commands"));
    }

    private List<QuestDef> questList(String path) {
        List<QuestDef> out = new ArrayList<>();
        for (Map<?, ?> m : getConfig().getMapList(path)) {
            try {
                Object targets = m.get("targets");
                java.util.Set<String> set = new java.util.HashSet<>();
                if (targets instanceof List<?> list) {
                    list.forEach(t -> set.add(String.valueOf(t).toUpperCase(java.util.Locale.ROOT)));
                }
                Object rewards = m.get("rewards");
                List<String> cmds = new ArrayList<>();
                if (rewards instanceof List<?> list) {
                    list.forEach(r -> cmds.add(String.valueOf(r)));
                }
                out.add(new QuestDef(String.valueOf(m.get("id")),
                        QuestDef.Type.valueOf(String.valueOf(m.get("type")).toUpperCase(java.util.Locale.ROOT)),
                        set, Integer.parseInt(String.valueOf(m.get("amount"))), String.valueOf(m.get("name")), cmds));
            } catch (RuntimeException e) {
                getLogger().warning(path + ": skipped a broken quest " + m + " (" + e.getMessage() + ")");
            }
        }
        return out;
    }

    /** The base /ah tax (a money sink) plus the mayor's tax, or nothing at all during the Free Market rule. */
    private int auctionTax(int base) {
        if (town == null) {
            return base;
        }
        if (town.effects().contains(RuleEffects.TAX_FREE_AH)) {
            return 0;
        }
        return base + town.town().taxPercent();
    }

    /** The mayor, monthly rules, rule ideas and recalls: /mayor, /veto, /laws, /recall. */
    private void enableTown(BotNotifier bot, StatsService stats) {
        if (!getConfig().getBoolean("town.enabled", true)) {
            getLogger().info("town.enabled is false: no mayor or monthly rules.");
            return;
        }
        town = new TownService(this, bot, stats, this::townSettings, () -> {
            FileConfiguration c = getConfig();
            return new TownService.Extras(c.getStringList("town.mayor.on-elect"), c.getStringList("town.mayor.on-leave"),
                    Duration.ofHours(Math.max(1, c.getInt("town.mayor.announce-cooldown-hours", 24))),
                    Duration.ofMinutes(Math.max(1, c.getInt("town.mayor.weather-cooldown-minutes", 60))),
                    c.getString("town.mansion", ""));
        });
        TownCommands commands = new TownCommands(town);
        for (String name : List.of("mayor", "veto", "laws", "recall")) {
            register(name, commands);
            Objects.requireNonNull(getCommand(name)).setTabCompleter(commands);
        }
        getServer().getPluginManager().registerEvents(new RuleEffects(this, town::effects), this);
        town.start();
    }

    private Town.Settings lastTownSettings;
    private String lastTownConfig;

    /** town: from config.yml. Re-read only when that section changes, and kept as it was if the new one is broken. */
    private Town.Settings townSettings() {
        ConfigurationSection t = getConfig().getConfigurationSection("town");
        String fingerprint = t == null ? "" : String.valueOf(t.getValues(true));
        if (lastTownSettings != null && fingerprint.equals(lastTownConfig)) {
            return lastTownSettings;
        }
        lastTownConfig = fingerprint;
        FileConfiguration c = getConfig();
        try {
            List<TownRule> pool = new ArrayList<>();
            for (Map<?, ?> m : c.getMapList("town.rules")) {
                Object id = m.get("id");
                Object name = m.get("name");
                if (id == null || name == null) {
                    getLogger().warning("town.rules: every rule needs an id and a name. Skipped " + m);
                    continue;
                }
                String effect = m.get("effect") == null ? "" : m.get("effect").toString();
                if (!effect.isEmpty() && !RuleEffects.ALL.contains(effect)) {
                    getLogger().warning("town.rules." + id + ": unknown effect " + effect + ". Skipped.");
                    continue;
                }
                pool.add(new TownRule(id.toString(), name.toString(), m.get("description") == null ? "" : m.get("description").toString(),
                        String.valueOf(m.get("kind")), effect, stringList(m.get("start-commands")), stringList(m.get("end-commands"))));
            }
            List<Integer> days = c.getIntegerList("town.rule-days");
            TownCalendar.Settings calendar = new TownCalendar.Settings(java.time.ZoneId.of(c.getString("town.zone", "Asia/Amman")),
                    days.isEmpty() ? List.of(1, 8, 15, 22) : days,
                    java.time.LocalTime.parse(c.getString("town.rule-time", "12:00")),
                    Duration.ofHours(Math.max(0, c.getInt("town.veto-hours", 48))),
                    Math.max(1, c.getInt("town.nominations-day", 22)), Math.max(2, c.getInt("town.voting-day", 26)),
                    launchElection(c));
            lastTownSettings = new Town.Settings(calendar,
                    Math.max(0, c.getInt("town.vetoes-per-month", 2)),
                    Math.max(0, c.getInt("town.signatures-needed", 5)),
                    Math.max(1, c.getInt("town.signatures-per-player", 2)),
                    Math.max(0, c.getLong("town.min-playtime-minutes", 60)),
                    Math.max(0, c.getInt("town.max-terms-in-row", 2)),
                    Duration.ofHours(Math.max(0, c.getInt("town.rally-cooldown-hours", 24))),
                    Math.max(1, c.getInt("town.recall.signatures", 10)),
                    Duration.ofDays(Math.max(1, c.getInt("town.recall.petition-days", 3))),
                    Duration.ofHours(Math.max(1, c.getInt("town.recall.vote-hours", 48))),
                    Math.max(1, Math.min(100, c.getInt("town.recall.yes-percent", 60))),
                    Duration.ofDays(Math.max(0, c.getInt("town.recall.cooldown-days", 7))),
                    java.time.LocalTime.parse(c.getString("town.mayor.pay-time", "12:00")),
                    Math.max(0, c.getLong("town.mayor.pay", 1000)),
                    Math.max(0, c.getInt("town.mayor.max-tax-percent", 5)),
                    c.getInt("town.suggestions.slot", 2),
                    Math.max(1, c.getInt("town.suggestions.votes-per-player", 3)),
                    pool);
        } catch (RuntimeException e) {
            getLogger().warning("The town section of config.yml is broken (" + e.getMessage() + ")."
                    + (lastTownSettings == null ? " Using the defaults." : " Keeping the last good settings."));
            if (lastTownSettings == null) {
                lastTownSettings = new Town.Settings(new TownCalendar.Settings(java.time.ZoneId.of("Asia/Amman"), List.of(1, 8, 15, 22),
                        java.time.LocalTime.NOON, Duration.ofHours(48), 22, 26), 2, 5, 2, 60, 2, Duration.ofHours(24), 10,
                        Duration.ofDays(3), Duration.ofHours(48), 60, Duration.ofDays(7), java.time.LocalTime.NOON, 1000, 5, 2, 3, List.of());
            }
        }
        return lastTownSettings;
    }

    /** town.launch-election, or null when it's empty or wrong (then there are only the monthly elections). */
    private TownCalendar.LaunchElection launchElection(FileConfiguration c) {
        String opens = c.getString("town.launch-election.opens", "");
        if (opens.isBlank()) {
            return null;
        }
        try {
            return new TownCalendar.LaunchElection(java.time.OffsetDateTime.parse(opens).toInstant(),
                    java.time.OffsetDateTime.parse(c.getString("town.launch-election.voting", "")).toInstant(),
                    java.time.OffsetDateTime.parse(c.getString("town.launch-election.ends", "")).toInstant());
        } catch (RuntimeException e) {
            getLogger().warning("town.launch-election is broken (" + e.getMessage() + "). Only monthly elections run.");
            return null;
        }
    }

    private static List<String> stringList(Object value) {
        List<String> out = new ArrayList<>();
        if (value instanceof List<?> list) {
            list.forEach(x -> out.add(String.valueOf(x)));
        }
        return out;
    }

    /** /ah auction house, /crates, /vitem custom items. */
    private void enableShopsAndCrates() {
        java.util.function.BooleanSupplier pack = () -> getConfig().getBoolean("menus.pack-backgrounds", false);
        AuctionHouse ah = new AuctionHouse(this, auctionStore, () -> {
            FileConfiguration c = getConfig();
            return new AuctionRules.Settings(c.getBoolean("auction.enabled", true), Math.max(1, c.getInt("auction.hours", 48)),
                    Math.max(1, c.getInt("auction.max-listings", 5)), Math.max(1, c.getLong("auction.min-price", 1)),
                    Math.max(1, c.getLong("auction.max-price", 1000000)), auctionTax(Math.max(0, c.getInt("auction.tax-percent", 5))));
        }, pack, Clock.systemUTC());
        if (town != null) {
            ah.onSale(town::auctionSale);
        }
        register("ah", ah);
        Objects.requireNonNull(getCommand("ah")).setTabCompleter(ah);
        ah.start();
        Crates crates = new Crates(this, crateStore, this::crateDefs, pack);
        register("crate", crates);
        Objects.requireNonNull(getCommand("crate")).setTabCompleter(crates);
        VetoItems items = new VetoItems(this);
        register("vitem", items);
        Objects.requireNonNull(getCommand("vitem")).setTabCompleter(items);
    }

    private Map<String, CrateRoll.Crate> crateDefs() {
        Map<String, CrateRoll.Crate> out = new java.util.LinkedHashMap<>();
        ConfigurationSection section = getConfig().getConfigurationSection("crates");
        if (section == null) {
            return out;
        }
        for (String id : section.getKeys(false)) {
            ConfigurationSection c = section.getConfigurationSection(id);
            if (c == null) {
                continue;
            }
            List<CrateRoll.Reward> rewards = new ArrayList<>();
            for (Map<?, ?> m : c.getMapList("rewards")) {
                try {
                    List<String> cmds = new ArrayList<>();
                    if (m.get("commands") instanceof List<?> list) {
                        list.forEach(x -> cmds.add(String.valueOf(x)));
                    }
                    rewards.add(new CrateRoll.Reward(String.valueOf(m.get("name")), Integer.parseInt(String.valueOf(m.get("weight"))), cmds));
                } catch (RuntimeException e) {
                    getLogger().warning("crates." + id + ": skipped a broken reward " + m);
                }
            }
            String key = id.toLowerCase(java.util.Locale.ROOT);
            out.put(key, new CrateRoll.Crate(key, c.getString("name", id), c.getString("icon", "CHEST"), rewards));
        }
        return out;
    }

    /** Money sinks (jado's pick, 5 Dec, all three): /buyhome, /cosmetics, and the clan fee (VetoCore clans since 0.13). */
    private void enableMoneySinks() {
        clans = new io.github.drizefrize0.vetocore.clans.Clans(this, clanStore, () -> new io.github.drizefrize0.vetocore.clans.ClanRules.Settings(
                Math.max(0, getConfig().getDouble("clans.fee", 2500)), Math.max(2, getConfig().getInt("clans.max-members", 10)),
                Math.max(1, getConfig().getInt("clans.invite-minutes", 5)), getConfig().getBoolean("clans.friendly-fire", false)),
                io.github.drizefrize0.vetocore.economy.Money::find);
        register("clan", clans);
        register("cc", clans);
        Objects.requireNonNull(getCommand("clan")).setTabCompleter(clans);
        getServer().getPluginManager().registerEvents(clans, this);
        ExtraHomes homes = new ExtraHomes(this, homeStore, this::homeSettings);
        register("buyhome", homes);
        Objects.requireNonNull(getCommand("buyhome")).setTabCompleter(homes);
        getServer().getPluginManager().registerEvents(homes, this);
        cosmetics = new Cosmetics(this, cosmeticStore, this::cosmeticDefs,
                () -> getConfig().getBoolean("cosmetics.enabled", true),
                () -> getConfig().getBoolean("menus.pack-backgrounds", false),
                () -> Map.of(getConfig().getString("nice-list.tag", "dreamer"), "Earn " + getConfig().getInt("nice-list.tag-points", 40)
                        + " Nice List points in the AFK lounge (/warp afk)."));
        register("cosmetics", cosmetics);
        Objects.requireNonNull(getCommand("cosmetics")).setTabCompleter(cosmetics);
        getServer().getPluginManager().registerEvents(cosmetics, this);
    }

    private HomeRules.Settings homeSettings() {
        FileConfiguration c = getConfig();
        Map<String, Integer> rankHomes = new java.util.LinkedHashMap<>();
        ConfigurationSection base = c.getConfigurationSection("extra-homes.rank-homes");
        if (base != null) {
            for (String key : base.getKeys(false)) {
                rankHomes.put(key, Math.max(0, base.getInt(key)));
            }
        }
        rankHomes.putIfAbsent("default", 3);
        return new HomeRules.Settings(c.getBoolean("extra-homes.enabled", true),
                Math.max(1, c.getLong("extra-homes.base-price", 5000)),
                Math.max(0, Math.min(HomeRules.MAX_TIER - 3, c.getInt("extra-homes.max-extra", 5))), rankHomes);
    }

    private String lastCosmeticConfig;
    private List<CosmeticRules.Def> cosmeticCache = List.of();

    /** Cosmetics from config.yml, re-read only when that section changes. */
    private List<CosmeticRules.Def> cosmeticDefs() {
        ConfigurationSection root = getConfig().getConfigurationSection("cosmetics");
        String fingerprint = root == null ? "" : String.valueOf(root.getValues(true));
        if (fingerprint.equals(lastCosmeticConfig)) {
            return cosmeticCache;
        }
        List<CosmeticRules.Def> out = new ArrayList<>();
        for (CosmeticRules.Kind kind : CosmeticRules.Kind.values()) {
            ConfigurationSection section = root == null ? null : root.getConfigurationSection(kind.configKey);
            if (section == null) {
                continue;
            }
            for (String id : section.getKeys(false)) {
                ConfigurationSection d = section.getConfigurationSection(id);
                if (d == null) {
                    continue;
                }
                String value = kind == CosmeticRules.Kind.TRAIL ? d.getString("particle") : d.getString("text");
                CosmeticRules.Def def = new CosmeticRules.Def(kind, id, d.getString("name", id), d.getLong("price", 0), value, d.getString("hex"));
                String problem = CosmeticRules.check(def);
                if (problem != null) {
                    getLogger().warning("cosmetics." + kind.configKey + "." + id + " skipped: " + problem);
                    continue;
                }
                out.add(def);
            }
        }
        lastCosmeticConfig = fingerprint;
        cosmeticCache = List.copyOf(out);
        return cosmeticCache;
    }

    /** /bounty: money on a player's head, paid to whoever kills them. */
    private void enableBounties() {
        bounties = new Bounties(this, bountyStore, guardStore, () -> {
            FileConfiguration c = getConfig();
            return new BountyRules.Settings(c.getBoolean("bounties.enabled", true),
                    Math.max(1, c.getLong("bounties.min", 100)), Math.max(1, c.getLong("bounties.max", 100000)),
                    Math.max(0, c.getInt("bounties.fee-percent", 10)));
        }, Clock.systemUTC());
        register("bounty", bounties);
        Objects.requireNonNull(getCommand("bounty")).setTabCompleter(bounties);
        getServer().getPluginManager().registerEvents(bounties, this);
    }

    private PlaytimeRanks playtimeRanks() {
        List<PlaytimeRanks.Rank> list = new ArrayList<>();
        ConfigurationSection section = getConfig().getConfigurationSection("ranks.playtime");
        if (section != null) {
            for (String id : section.getKeys(false)) {
                ConfigurationSection r = section.getConfigurationSection(id);
                if (r == null || r.getInt("hours", -1) < 0) {
                    getLogger().warning("ranks.playtime." + id + " needs hours: <number>. Skipped.");
                    continue;
                }
                list.add(new PlaytimeRanks.Rank(id, r.getString("name", id), r.getInt("hours"), r.getStringList("commands")));
            }
        }
        return new PlaytimeRanks(list);
    }

    /** /invitedby and /invites: bring a friend, get rewards at 1, 3 and 5, and race for the top inviter rank. */
    private void enableInvites(BotNotifier bot) {
        Invites invites = new Invites(this, inviteStore, guardStore, bot, () -> {
            FileConfiguration c = getConfig();
            return new Invites.Settings(
                    c.getBoolean("invites.enabled", true),
                    Math.max(1, c.getInt("invites.claim-within-minutes", 60)),
                    Math.max(1, c.getInt("invites.required-minutes", 120)),
                    Math.max(0, c.getInt("invites.max-per-inviter", 0)),
                    inviteMilestones(c),
                    c.getStringList("invites.invitee-commands"),
                    inviteRace(c));
        }, Clock.systemUTC(), top -> leaderboards.update("invites", top.stream()
                .map(s -> new io.github.drizefrize0.vetocore.leaderboard.LeaderboardText.Row(s.name(), s.invites())).toList()));
        for (String name : List.of("invitedby", "invites")) {
            register(name, invites);
            Objects.requireNonNull(getCommand(name)).setTabCompleter(invites);
        }
        invites.start();
    }

    private List<InviteRules.Milestone> inviteMilestones(FileConfiguration c) {
        List<InviteRules.Milestone> out = new ArrayList<>();
        for (Map<?, ?> m : c.getMapList("invites.milestones")) {
            try {
                int invites = Integer.parseInt(String.valueOf(m.get("invites")));
                if (invites < 1) {
                    throw new IllegalArgumentException("invites must be 1 or more");
                }
                out.add(new InviteRules.Milestone(invites, String.valueOf(m.get("reward")), stringList(m.get("commands"))));
            } catch (IllegalArgumentException e) {
                getLogger().warning("invites.milestones: skipped a broken one " + m + " (" + e.getMessage() + ")");
            }
        }
        out.sort(java.util.Comparator.comparingInt(InviteRules.Milestone::invites));
        return out;
    }

    /** Null = no race (switched off, or the dates are broken). */
    private InviteRules.Race inviteRace(FileConfiguration c) {
        if (!c.getBoolean("invites.race.enabled", true)) {
            return null;
        }
        try {
            Instant start = OffsetDateTime.parse(c.getString("invites.race.start", "")).toInstant();
            Instant end = OffsetDateTime.parse(c.getString("invites.race.end", "")).toInstant();
            return new InviteRules.Race(start, end, c.getString("invites.race.prize", "a prize"),
                    c.getStringList("invites.race.exclude"), c.getStringList("invites.race.commands"));
        } catch (DateTimeParseException e) {
            getLogger().warning("invites.race start and end must look like 2027-01-15T18:00:00+03:00. The race is off.");
            return null;
        }
    }

    private ServerVotes.Settings serverVoteSettings() {
        FileConfiguration c = getConfig();
        java.time.ZoneId zone;
        try {
            zone = java.time.ZoneId.of(c.getString("votes.zone", "Asia/Amman"));
        } catch (java.time.DateTimeException e) {
            zone = java.time.ZoneId.of("Asia/Amman");
        }
        List<ServerVotes.Site> sites = new java.util.ArrayList<>();
        for (Map<?, ?> entry : c.getMapList("votes.sites")) {
            Object name = entry.get("name");
            Object url = entry.get("url");
            if (name != null && url != null && url.toString().startsWith("https://")) {
                sites.add(new ServerVotes.Site(name.toString(), url.toString()));
            }
        }
        return new ServerVotes.Settings(
                c.getBoolean("votes.enabled", true),
                Duration.ofHours(Math.max(1, c.getInt("votes.cooldown-hours", 20))),
                zone,
                c.getStringList("votes.rewards"),
                c.getBoolean("votes.broadcast", true),
                sites,
                c.getStringList("votes.monthly-winner-commands"));
    }

    private String lastEventError;

    private EventSchedule eventSchedule() {
        FileConfiguration c = getConfig();
        if (!c.getBoolean("events.enabled", true)) {
            return null;
        }
        try {
            List<EventSchedule.Event> rotation = new java.util.ArrayList<>();
            for (Map<?, ?> entry : c.getMapList("events.rotation")) {
                Object name = entry.get("name");
                Object description = entry.get("description");
                if (name != null) {
                    rotation.add(new EventSchedule.Event(name.toString(), description == null ? "" : description.toString()));
                }
            }
            EventSchedule schedule = new EventSchedule(
                    java.time.DayOfWeek.valueOf(c.getString("events.day", "SATURDAY").toUpperCase(java.util.Locale.ROOT)),
                    java.time.LocalTime.parse(c.getString("events.time", "19:00")),
                    java.time.ZoneId.of(c.getString("events.zone", "Asia/Amman")),
                    LocalDate.parse(c.getString("events.first", "2027-01-02")),
                    rotation);
            lastEventError = null;
            return schedule;
        } catch (RuntimeException e) {
            String error = e.getMessage();
            if (!java.util.Objects.equals(error, lastEventError)) {
                lastEventError = error;
                getLogger().warning("Weekly events are off: the events section in config.yml is broken (" + error + ")");
            }
            return null;
        }
    }

    /** Anti-VPN and alt alerts. */
    private void enableGuard(BotNotifier bot) {
        Clock clock = Clock.systemUTC();
        int keepDays = getConfig().getInt("guard.keep-days", 180);
        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            try {
                int gone = guardStore.forgetBefore(clock.instant().minus(Duration.ofDays(Math.max(1, keepDays))));
                if (gone > 0) {
                    getLogger().info("Guard: forgot " + gone + " logins older than " + keepDays + " days.");
                }
            } catch (SQLException e) {
                getLogger().log(Level.WARNING, "Guard cleanup failed", e);
            }
        });
        VpnChecker vpn = new VpnChecker(getConfig().getString("guard.vpn.proxycheck-key", ""), clock);
        getServer().getPluginManager().registerEvents(new GuardListener(this, guardStore, vpn, bot, () -> {
            FileConfiguration c = getConfig();
            return new GuardListener.Settings(
                    c.getBoolean("guard.vpn.block", true),
                    c.getStringList("guard.vpn.bypass"),
                    c.getString("guard.vpn.message", "VPNs and proxies aren't allowed on Veto SMP. Turn it off and rejoin."),
                    c.getBoolean("guard.alt-alerts", true));
        }, clock), this);
        register("alts", new AltsCommand(this, guardStore));
    }

    /** /house: the spawn houses players can rent. A share of every rent goes to the mayor. */
    private void enableHouses() {
        houses = new io.github.drizefrize0.vetocore.houses.Houses(this, houseStore, this::houseSettings, this::hubCenter, rent -> {
            if (town != null) {
                town.payMayor(io.github.drizefrize0.vetocore.houses.HouseRules.mayorShare(rent, houseSettings().mayorPercent()), "Your share of a house rent");
            }
        }, this::houseBoard, Clock.systemUTC());
        io.github.drizefrize0.vetocore.houses.HouseCommand command = new io.github.drizefrize0.vetocore.houses.HouseCommand(houses,
                () -> getConfig().getBoolean("menus.pack-backgrounds", false));
        register("house", command);
        Objects.requireNonNull(getCommand("house")).setTabCompleter(command);
        try {
            houses.start();
        } catch (SQLException e) {
            getLogger().log(Level.SEVERE, "Could not read houses.db. Renting is off until this is fixed.", e);
            houses = null;
            register("house", (sender, c, label, args) -> {
                sender.sendMessage("Houses are off right now. Tell staff.");
                return true;
            });
        }
    }

    /** A clan office shows the clan's name; a campaign HQ shows the candidate and slogan while they're running. */
    private String[] houseBoard(java.util.UUID owner, io.github.drizefrize0.vetocore.houses.HouseType type) {
        if (type == io.github.drizefrize0.vetocore.houses.HouseType.CLAN && clans != null) {
            String clan = clans.placeholder(owner, "clan_name");
            return clan == null || clan.isEmpty() ? null : new String[] {clan, type.label};
        }
        if (type == io.github.drizefrize0.vetocore.houses.HouseType.CAMPAIGN && town != null) {
            var candidate = town.town().state().candidates.get(owner.toString());
            return candidate == null ? null : new String[] {"Vote " + candidate.name,
                    candidate.slogan == null || candidate.slogan.isBlank() ? "for mayor" : candidate.slogan};
        }
        return null;
    }

    private io.github.drizefrize0.vetocore.houses.HouseRules.Settings houseSettings() {
        FileConfiguration c = getConfig();
        Map<String, Long> prices = new HashMap<>();
        ConfigurationSection section = c.getConfigurationSection("houses.prices");
        if (section != null) {
            section.getKeys(false).forEach(tier -> prices.put(tier, section.getLong(tier)));
        }
        java.util.Set<String> blocked = new java.util.HashSet<>();
        c.getStringList("houses.blocked-blocks").forEach(b -> blocked.add(b.toUpperCase(java.util.Locale.ROOT)));
        return new io.github.drizefrize0.vetocore.houses.HouseRules.Settings(c.getBoolean("houses.enabled", true), prices,
                Duration.ofDays(Math.max(1, c.getInt("houses.period-days", 7))), Duration.ofDays(Math.max(0, c.getInt("houses.grace-days", 3))),
                Math.max(1, c.getInt("houses.max-per-player", 1)), Math.max(1, c.getInt("houses.max-periods-ahead", 4)),
                Math.max(0, c.getInt("houses.max-trusted", 10)), Math.max(0, Math.min(100, c.getInt("houses.mayor-percent", 15))), blocked);
    }

    /** Extra scoreboard placeholders (event, season, bounty). Null = unknown, so PlaceholderAPI shows it raw. */
    private String placeholder(org.bukkit.OfflinePlayer player, String key) {
        String hud = hudPlaceholder(player, key);
        if (hud != null) {
            return hud;
        }
        Instant now = Instant.now();
        switch (key) {
            case "bounty" -> {
                return player == null || bounties == null ? "0" : Long.toString(bounties.cachedTotal(player.getUniqueId()));
            }
            case "event", "event_when" -> {
                EventSchedule schedule = eventSchedule();
                if (schedule == null || schedule.rotation().isEmpty()) {
                    return "-";
                }
                // An event counts as "next" until an hour after it starts, so the board shows LIVE meanwhile.
                EventSchedule.Occurrence next = schedule.next(now.minus(Duration.ofHours(1)));
                return key.equals("event") ? next.event().name()
                        : io.github.drizefrize0.vetocore.events.EventText.when(next.start(), now, schedule.zone());
            }
            case "end_status" -> {
                return endGate == null ? "" : endGate.status();
            }
            case "holiday" -> {
                return io.github.drizefrize0.vetocore.leaderboard.LeaderboardText.holiday(
                        LocalDate.now(java.time.ZoneId.of("Asia/Amman")));
            }
            case "season_days" -> {
                long days = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(java.time.ZoneId.of("Asia/Amman")), season().endDate());
                return Long.toString(Math.max(0, days));
            }
            default -> {
                if (key.startsWith("house_")) {
                    return houses == null ? null : houses.placeholder(key);
                }
                String clan = clans == null ? null : clans.placeholder(player == null ? null : player.getUniqueId(), key);
                if (clan != null) {
                    return clan;
                }
                String board = leaderboards == null ? null : leaderboards.placeholder(key);
                return board != null || town == null ? board : town.placeholder(key);
            }
        }
    }

    /** Resource-pack scoreboard and tab list placeholders (hud.HudText). Null = not one of them. */
    private String hudPlaceholder(org.bukkit.OfflinePlayer player, String key) {
        if (key.endsWith("_short") && key.length() > 6) {
            String full = placeholder(player, key.substring(0, key.length() - 6));
            return full == null ? null : io.github.drizefrize0.vetocore.hud.HudText.shorten(full, getConfig().getInt("hud.max-chars", 15));
        }
        if (!key.startsWith("hud_") && !key.equals("playtime") && !key.equals("radio_now")) {
            return null;
        }
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Amman"));
        io.github.drizefrize0.vetocore.hud.HudText.Theme theme =
                io.github.drizefrize0.vetocore.hud.HudText.theme(getConfig().getString("hud.theme", "auto"), today);
        return switch (key) {
            case "hud_board" -> io.github.drizefrize0.vetocore.hud.HudText.board(theme);
            case "hud_tab" -> io.github.drizefrize0.vetocore.hud.HudText.tab(theme);
            case "hud_tab_footer" -> io.github.drizefrize0.vetocore.hud.HudText.tabFooter(theme);
            case "hud_holiday_icon" -> io.github.drizefrize0.vetocore.hud.HudText.holidayIcon(
                    io.github.drizefrize0.vetocore.leaderboard.LeaderboardText.holiday(today));
            case "hud_holiday" -> io.github.drizefrize0.vetocore.hud.HudText.holidayLine(
                    io.github.drizefrize0.vetocore.leaderboard.LeaderboardText.holiday(today),
                    java.time.temporal.ChronoUnit.DAYS.between(today, season().endDate()));
            case "radio_now" -> {   // scoreboard "Now playing" line (jado, 9 Dec)
                org.bukkit.entity.Player online = player == null ? null : player.getPlayer();
                String now = online == null || radio == null ? null : radio.nowPlaying(online);
                yield now == null ? "Music off" : io.github.drizefrize0.vetocore.hud.HudText.shorten(now, 18);
            }
            case "playtime" -> {
                org.bukkit.entity.Player online = player == null ? null : player.getPlayer();
                yield online == null ? "-" : io.github.drizefrize0.vetocore.hud.HudText.playtime(
                        online.getStatistic(org.bukkit.Statistic.PLAY_ONE_MINUTE));
            }
            default -> null;
        };
    }

    /** Hub music (/music) and the present hunt (/presents). Both use hub.center, set by /vetosetup hub. */
    private void enableHub() {
        io.github.drizefrize0.vetocore.hub.HubMusic music = new io.github.drizefrize0.vetocore.hub.HubMusic(this,
                this::hubCenter, () -> getConfig().getInt("hub.music-radius", 110),
                () -> getConfig().getBoolean("hub.music", true));
        // Real recorded songs (radio.yml + the music pack). When it has tracks, the bell carols stay quiet.
        io.github.drizefrize0.vetocore.hub.HubRadio radio = new io.github.drizefrize0.vetocore.hub.HubRadio(this,
                this::hubCenter, music.mutedKey());
        getServer().getPluginManager().registerEvents(radio, this);
        music.setRadio(radio);
        this.radio = radio;
        register("music", music);
        hunt = new io.github.drizefrize0.vetocore.hub.PresentHunt(this,
                () -> getConfig().getStringList("hunt.reward-commands"));
        getServer().getPluginManager().registerEvents(hunt, this);
        register("presents", hunt);
        io.github.drizefrize0.vetocore.hub.HubPortals portals = new io.github.drizefrize0.vetocore.hub.HubPortals(this,
                endGate::notice);
        getServer().getPluginManager().registerEvents(portals, this);
        register("hubportal", portals);
        pets = new io.github.drizefrize0.vetocore.hub.HubPets(this, this::hubCenter);
        new io.github.drizefrize0.vetocore.hub.TreeTwinkle(this, this::hubCenter);
        getServer().getPluginManager().registerEvents(pets, this);
        getServer().getPluginManager().registerEvents(new io.github.drizefrize0.vetocore.hub.SnowballFun(
                this::hubCenter, () -> getConfig().getInt("hub.music-radius", 110),
                () -> getConfig().getBoolean("hub.snowball-fights", false)), this);
        getServer().getPluginManager().registerEvents(new io.github.drizefrize0.vetocore.hub.SpawnWelcome(this,
                this::hubCenter, this::fillPlaceholders), this);
        lounge = new io.github.drizefrize0.vetocore.hub.AfkLounge(this, player -> {
            if (cosmetics != null) {
                cosmetics.grantTag(player, getConfig().getString("nice-list.tag", "dreamer"));
            }
        });
        getServer().getPluginManager().registerEvents(lounge, this);
        register("nicelist", lounge);
        Objects.requireNonNull(getCommand("nicelist")).setTabCompleter(lounge);
    }

    private EndGate endGate;
    private Cosmetics cosmetics;
    private io.github.drizefrize0.vetocore.hub.PresentHunt hunt;
    private io.github.drizefrize0.vetocore.hub.AfkLounge lounge;
    private io.github.drizefrize0.vetocore.hub.HubRadio radio;
    private io.github.drizefrize0.vetocore.hub.HubPets pets;

    private static final java.util.regex.Pattern VETO_PLACEHOLDER = java.util.regex.Pattern.compile("%vetocore_([a-z0-9_]+)%");

    /** Fills %...% for showcase text: PlaceholderAPI when it's installed, else just VetoCore's own placeholders. */
    private String fillPlaceholders(String line) {
        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            return me.clip.placeholderapi.PlaceholderAPI.setPlaceholders((org.bukkit.OfflinePlayer) null, line);
        }
        java.util.regex.Matcher m = VETO_PLACEHOLDER.matcher(line);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String v = placeholder(null, m.group(1));
            m.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(v == null ? m.group() : v));
        }
        return m.appendTail(out).toString();
    }

    /** hub.center ("world,x,y,z"), or null before /vetosetup hub has run. */
    private org.bukkit.Location hubCenter() {
        String[] p = getConfig().getString("hub.center", "").split(",");
        if (p.length != 4) {
            return null;
        }
        org.bukkit.World world = getServer().getWorld(p[0]);
        try {
            return world == null ? null : new org.bukkit.Location(world, Integer.parseInt(p[1]) + 0.5,
                    Integer.parseInt(p[2]), Integer.parseInt(p[3]) + 0.5);
        } catch (NumberFormatException e) {
            return null;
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
        boolean fresh = !hasSecret(config, "api.token");
        String token = ensureSecret(config, "api.token");
        if (fresh) {
            getLogger().info("Generated a new api.token in config.yml. Put the same value in the bot's .env.");
        }
        return token;
    }

    private static boolean hasSecret(FileConfiguration config, String path) {
        String value = config.getString(path, "");
        return value != null && value.length() >= 32;
    }

    /** Returns the secret at this path, making and saving a strong random one if it's missing. */
    private String ensureSecret(FileConfiguration config, String path) {
        if (hasSecret(config, path)) {
            return config.getString(path);
        }
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        config.set(path, secret);
        saveConfig();
        return secret;
    }

    private void register(String name, CommandExecutor executor) {
        Objects.requireNonNull(getCommand(name), "Command missing from plugin.yml: " + name).setExecutor(executor);
    }
}
