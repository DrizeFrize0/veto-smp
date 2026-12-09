package io.github.drizefrize0.vetocore.admin;

import io.github.drizefrize0.vetocore.admin.AdminActions.PlayerAction;
import io.github.drizefrize0.vetocore.admin.AdminActions.Reason;
import io.github.drizefrize0.vetocore.admin.AdminActions.ServerAction;
import io.github.drizefrize0.vetocore.menu.Menu;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;

/**
 * /admin: one chest menu to run the server. /admin opens the server page, /admin <name> opens a player.
 * Every button runs a normal command as the staff member, so permissions, logs and plugin rules all
 * still apply. Risky buttons (bans, password resets, opening the End) ask "are you sure?" first.
 */
public final class AdminMenu implements CommandExecutor, TabCompleter {

    public static final String PERMISSION = "vetocore.admin";
    private static final int PER_PAGE = 45;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm").withZone(ZoneId.of("Asia/Amman"));

    private final AdminLog log;
    private final Logger logger;

    public AdminMenu(AdminLog log, Logger logger) {
        this.log = log;
        this.logger = logger;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Players only. From the console, type the commands directly.");
            return true;
        }
        if (!player.hasPermission(PERMISSION)) {
            player.sendMessage(Component.text("You don't have access to the admin menu.", NamedTextColor.RED));
            return true;
        }
        if (args.length == 0) {
            openServer(player);
        } else if (AdminActions.validName(args[0])) {
            openPlayer(player, args[0]);
        } else {
            player.sendMessage(Component.text("That's not a valid player name.", NamedTextColor.RED));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        if (args.length != 1 || !sender.hasPermission(PERMISSION)) {
            return List.of();
        }
        String start = args[0].toLowerCase(Locale.ROOT);
        return Bukkit.getOnlinePlayers().stream().map(Player::getName)
                .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(start)).sorted().toList();
    }

    // ------------------------------------------------------------------ server page

    private void openServer(Player staff) {
        Menu menu = new Menu(3, "Admin · Server", false);
        int online = Bukkit.getOnlinePlayers().size();
        menu.set(10, Material.PLAYER_HEAD, "Players", List.of(online + " online", "", "Click to pick one", "Offline player: /admin <name>"),
                p -> openPlayers(p, 0));
        boolean whitelist = Bukkit.hasWhitelist();
        menu.set(11, whitelist ? Material.IRON_DOOR : Material.OAK_DOOR, "Whitelist: " + (whitelist ? "ON" : "OFF"),
                List.of(whitelist ? "Only whitelisted players can join" : "Anyone can join", "", "Click to turn it " + (whitelist ? "off" : "on")),
                p -> server(p, whitelist ? ServerAction.WHITELIST_OFF : ServerAction.WHITELIST_ON));
        menu.set(12, Material.END_PORTAL_FRAME, "End gate", List.of("Open or lock the End"), this::openEndGate);
        menu.set(13, Material.CHEST, "Save the world", List.of("Writes everything to disk now"), p -> server(p, ServerAction.SAVE));
        menu.set(14, Material.SUNFLOWER, "Make it day", List.of("/time set day"), p -> server(p, ServerAction.DAY));
        menu.set(15, Material.BLUE_ORCHID, "Clear weather", List.of("/weather clear"), p -> server(p, ServerAction.CLEAR));
        menu.set(16, Material.FIREWORK_ROCKET, "Events", List.of("The weekly event schedule"), p -> server(p, ServerAction.EVENTS));
        menu.set(19, Material.CLOCK, "Season", List.of("Current season and reset date"), p -> server(p, ServerAction.SEASON));
        menu.set(20, Material.ITEM_FRAME, "Reload hub displays", List.of("Leaderboards, notice board (showcase.yml)"),
                p -> server(p, ServerAction.SHOWCASE_RELOAD));
        menu.set(22, Material.REDSTONE, "Server health", health(), null);
        menu.set(25, Material.WRITABLE_BOOK, "Admin log", List.of("Every click here is saved in", "plugins/VetoCore/admin-log.txt"), null);
        menu.open(staff);
    }

    private List<String> health() {
        double[] tps = Bukkit.getTPS();
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
        long maxMb = rt.maxMemory() / (1024 * 1024);
        return List.of(
                String.format(Locale.ROOT, "TPS: %.1f (1m) %.1f (5m)", Math.min(20, tps[0]), Math.min(20, tps[1])),
                "Memory: " + usedMb + " / " + maxMb + " MB",
                "Online: " + Bukkit.getOnlinePlayers().size() + " / " + Bukkit.getMaxPlayers());
    }

    private void openEndGate(Player staff) {
        Menu menu = new Menu(3, "Admin · End gate", false);
        menu.set(11, Material.ENDER_EYE, "Status", List.of("Is the End open?"), p -> server(p, ServerAction.END_STATUS));
        menu.set(13, Material.LIME_DYE, "Open the End", List.of("For the opening event. Asks first."), p -> server(p, ServerAction.END_OPEN));
        menu.set(15, Material.RED_DYE, "Lock the End", List.of("Asks first."), p -> server(p, ServerAction.END_CLOSE));
        menu.set(22, Material.ARROW, "Back", List.of(), this::openServer);
        menu.open(staff);
    }

    // ------------------------------------------------------------------ players

    private void openPlayers(Player staff, int page) {
        List<String> names = Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        int pages = AdminActions.pages(names.size(), PER_PAGE);
        int current = Math.min(page, pages - 1);
        Menu menu = new Menu(6, "Admin · Players " + (current + 1) + "/" + pages, false);
        int slot = 0;
        for (String name : AdminActions.page(names, current, PER_PAGE)) {
            Player target = Bukkit.getPlayerExact(name);
            if (target == null) {
                continue;
            }
            menu.setItem(slot++, head(target, name, List.of("Click to manage")), p -> openPlayer(p, name));
        }
        if (current > 0) {
            menu.set(45, Material.ARROW, "Previous page", List.of(), p -> openPlayers(p, current - 1));
        }
        menu.set(49, Material.BARRIER, "Back", List.of(), this::openServer);
        if (current < pages - 1) {
            menu.set(53, Material.ARROW, "Next page", List.of(), p -> openPlayers(p, current + 1));
        }
        menu.open(staff);
    }

    private void openPlayer(Player staff, String name) {
        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(name);
        Player online = Bukkit.getPlayerExact(name);
        Menu menu = new Menu(6, "Admin · " + name, false);
        List<String> info = new ArrayList<>();
        if (online != null) {
            info.add("Online now");
            info.add("World: " + online.getWorld().getName());
        } else if (target != null && target.hasPlayedBefore()) {
            info.add("Offline. Last seen " + DATE.format(Instant.ofEpochMilli(target.getLastSeen())));
        } else {
            info.add("Never joined this server");
        }
        if (target != null && target.hasPlayedBefore()) {
            info.add("First joined " + DATE.format(Instant.ofEpochMilli(target.getFirstPlayed())));
        }
        menu.setItem(4, head(target, name, info), null);

        // Row 2: look
        action(menu, 10, Material.ENDER_PEARL, "Teleport to", name, PlayerAction.TELEPORT);
        action(menu, 11, Material.CHEST, "Inventory", name, PlayerAction.INVSEE);
        action(menu, 12, Material.ENDER_CHEST, "Ender chest", name, PlayerAction.ENDERSEE);
        action(menu, 13, Material.NAME_TAG, "Who is", name, PlayerAction.WHOIS);
        action(menu, 14, Material.PAPER, "Warnings", name, PlayerAction.WARNINGS);
        action(menu, 15, Material.SPYGLASS, "Alt accounts", name, PlayerAction.ALTS);
        action(menu, 16, Material.STONE_PICKAXE, "Block log (3 days)", name, PlayerAction.LOOKUP);
        // Row 3: punish
        reasonAction(menu, 19, Material.YELLOW_DYE, "Warn", name, PlayerAction.WARN);
        action(menu, 20, Material.LEATHER_BOOTS, "Kick", name, PlayerAction.KICK);
        action(menu, 21, Material.WHITE_WOOL, "Mute 1 hour", name, PlayerAction.MUTE_1H);
        reasonAction(menu, 22, Material.ORANGE_DYE, "Tempban 1 day", name, PlayerAction.TEMPBAN_1D);
        reasonAction(menu, 23, Material.RED_DYE, "Tempban 7 days", name, PlayerAction.TEMPBAN_7D);
        reasonAction(menu, 24, Material.NETHERITE_AXE, "Ban", name, PlayerAction.BAN);
        action(menu, 25, Material.LIME_DYE, "Unban", name, PlayerAction.UNBAN);
        // Row 4: login
        action(menu, 28, Material.BOOK, "Login info", name, PlayerAction.LOGIN_INFO);
        action(menu, 29, Material.TRIPWIRE_HOOK, "Reset password", name, PlayerAction.RESET_PASSWORD,
                "Deletes their login. They /register again", "next time they join. Use when a", "player forgot their password.");
        action(menu, 30, Material.GOLD_INGOT, "Mark as premium", name, PlayerAction.SET_PREMIUM,
                "Auto-login with Mojang check.", "Only if they own a paid account,", "or they can't join any more.");
        action(menu, 31, Material.IRON_INGOT, "Mark as cracked", name, PlayerAction.SET_CRACKED,
                "Back to password login.");
        action(menu, 33, Material.SHIELD, "Force PvP off", name, PlayerAction.PVP_OFF);

        menu.set(49, Material.BARRIER, "Back", List.of(), p -> openPlayers(p, 0));
        menu.open(staff);
    }

    private ItemStack head(OfflinePlayer owner, String name, List<String> lore) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        if (owner != null) {
            meta.setOwningPlayer(owner);
        }
        meta.displayName(Component.text(name, NamedTextColor.AQUA, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));
        meta.lore(lore.stream().map(l -> (Component) Component.text(l, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)).toList());
        item.setItemMeta(meta);
        return item;
    }

    private void action(Menu menu, int slot, Material icon, String label, String name, PlayerAction action, String... extra) {
        List<String> lore = new ArrayList<>(List.of(extra));
        if (action.confirm) {
            lore.add("Asks you to confirm.");
        }
        lore.add("");
        lore.add("/" + AdminActions.command(action, name, null));
        menu.set(slot, icon, label, lore, p -> confirmOrRun(p, AdminActions.command(action, name, null), action.confirm, action.lookOnly(),
                () -> openPlayer(p, name)));
    }

    private void reasonAction(Menu menu, int slot, Material icon, String label, String name, PlayerAction action) {
        menu.set(slot, icon, label, List.of("Pick a reason next"), p -> openReasons(p, label, name, action));
    }

    private void openReasons(Player staff, String label, String name, PlayerAction action) {
        Menu menu = new Menu(3, label + " · " + name, false);
        Material[] icons = {Material.DIAMOND_SWORD, Material.TNT, Material.OAK_SIGN, Material.REPEATER, Material.BOOK};
        int slot = 11;
        for (Reason reason : Reason.values()) {
            String cmd = AdminActions.command(action, name, reason);
            menu.set(slot, icons[reason.ordinal()], reason.text, List.of("", "/" + cmd),
                    p -> confirmOrRun(p, cmd, action.confirm, false, () -> openPlayer(p, name)));
            slot++;
        }
        menu.set(22, Material.ARROW, "Back", List.of(), p -> openPlayer(p, name));
        menu.open(staff);
    }

    // ------------------------------------------------------------------ running

    private void server(Player staff, ServerAction action) {
        confirmOrRun(staff, action.command, action.confirm, false, () -> openServer(staff));
    }

    private void confirmOrRun(Player staff, String command, boolean confirm, boolean quiet, Runnable back) {
        if (!confirm) {
            run(staff, command, quiet);
            return;
        }
        Menu menu = new Menu(3, "Are you sure?", false);
        menu.set(11, Material.LIME_CONCRETE, "Yes, do it", List.of("/" + command), p -> run(p, command, false));
        menu.set(13, Material.PAPER, "/" + command, List.of("This can't easily be undone."), null);
        menu.set(15, Material.RED_CONCRETE, "No, go back", List.of(), p -> back.run());
        menu.open(staff);
    }

    private void run(Player staff, String command, boolean quiet) {
        staff.closeInventory();
        // Re-checked on every click: someone demoted while the menu was open can't keep using it.
        if (!staff.hasPermission(PERMISSION)) {
            staff.sendMessage(Component.text("You don't have access to the admin menu any more.", NamedTextColor.RED));
            return;
        }
        try {
            log.write(staff.getName(), command);
        } catch (IOException e) {
            logger.warning("Couldn't write the admin log: " + e.getMessage());
        }
        logger.info("[Admin] " + staff.getName() + " ran /" + command);
        if (!quiet) {
            Component note = Component.text("[Admin] " + staff.getName() + ": /" + command, NamedTextColor.DARK_GRAY);
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (other != staff && other.hasPermission(PERMISSION)) {
                    other.sendMessage(note);
                }
            }
        }
        staff.performCommand(command);
    }
}
