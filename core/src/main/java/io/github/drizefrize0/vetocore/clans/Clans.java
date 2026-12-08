package io.github.drizefrize0.vetocore.clans;

import io.github.drizefrize0.vetocore.economy.Money;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

/**
 * /clan and /cc. VetoCore's own clans (jado's pick, 8 Dec), replacing SimpleClans, which crashes on 26.3.
 *
 * /clan create &lt;TAG&gt; &lt;name&gt;   costs clans.fee ($2,500), you become leader
 * /clan invite &lt;player&gt; | join &lt;TAG&gt; | leave | kick &lt;player&gt; | leader &lt;player&gt; | disband confirm
 * /clan info [TAG] | list | sethome | home
 * /cc &lt;message&gt;  clan chat
 * Clan members can't hurt each other unless clans.friendly-fire is true.
 */
public final class Clans implements TabExecutor, Listener {

    private record Invite(String tag, long sent) {
    }

    private final Plugin plugin;
    private final ClanStore store;
    private final Supplier<ClanRules.Settings> settings;
    private final Supplier<Money> money;
    private final Map<UUID, String> memberOf = new ConcurrentHashMap<>();
    private final Map<String, ClanStore.Clan> clans = new ConcurrentHashMap<>();
    private final Map<UUID, Invite> invites = new ConcurrentHashMap<>();

    public Clans(Plugin plugin, ClanStore store, Supplier<ClanRules.Settings> settings, Supplier<Money> money) {
        this.plugin = plugin;
        this.store = store;
        this.settings = settings;
        this.money = money;
        reloadCache();
    }

    private void reloadCache() {
        try {
            memberOf.clear();
            memberOf.putAll(store.memberships());
            clans.clear();
            for (ClanStore.Clan c : store.all()) {
                clans.put(c.tag(), c);
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Clans: could not read clans.db", e);
        }
    }

    /** %vetocore_clan_tag% / %vetocore_clan_name% ("" when not in a clan). Null for other keys. */
    public String placeholder(UUID player, String key) {
        if (!key.equals("clan_tag") && !key.equals("clan_name") && !key.equals("clan")) {
            return null;
        }
        String tag = player == null ? null : memberOf.get(player);
        ClanStore.Clan c = tag == null ? null : clans.get(tag);
        if (c == null) {
            return key.equals("clan") ? "-" : "";
        }
        return key.equals("clan_tag") ? c.tag() : c.name();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (settings.get().friendlyFire() || !(event.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = event.getDamager() instanceof Player p ? p
                : event.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player s ? s : null;
        if (attacker == null || attacker.equals(victim)) {
            return;
        }
        String a = memberOf.get(attacker.getUniqueId());
        if (a != null && a.equals(memberOf.get(victim.getUniqueId()))) {
            event.setCancelled(true);
        }
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Players only.");
            return true;
        }
        try {
            if (command.getName().equalsIgnoreCase("cc")) {
                return chat(p, String.join(" ", args));
            }
            String sub = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
            switch (sub) {
                case "create" -> create(p, args);
                case "invite" -> invite(p, args);
                case "join", "accept" -> join(p, args);
                case "leave" -> leave(p);
                case "kick" -> kick(p, args);
                case "leader" -> leader(p, args);
                case "disband" -> disband(p, args);
                case "sethome" -> setHome(p);
                case "home" -> home(p);
                case "list" -> list(p);
                case "info" -> info(p, args.length > 1 ? args[1] : null);
                default -> help(p);
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Clans: database error for " + p.getName(), e);
            p.sendMessage(Component.text("Something went wrong saving that. Tell staff.", NamedTextColor.RED));
        }
        return true;
    }

    private void help(Player p) {
        p.sendMessage(Component.text("Clans: /clan create <TAG> <name> ($" + fee() + "), invite, join <TAG>, leave, kick, leader, "
                + "disband, info [TAG], list, sethome, home. Clan chat: /cc <message>", NamedTextColor.AQUA));
    }

    private String fee() {
        return String.format(Locale.ROOT, "%,.0f", settings.get().fee());
    }

    private ClanStore.Clan mine(Player p) {
        String tag = memberOf.get(p.getUniqueId());
        return tag == null ? null : clans.get(tag);
    }

    private boolean isLeader(Player p, ClanStore.Clan c) {
        return c != null && c.leader().equals(p.getUniqueId());
    }

    private void create(Player p, String[] args) throws SQLException {
        if (args.length < 3) {
            p.sendMessage(Component.text("Usage: /clan create <TAG> <name>   e.g. /clan create OWL Snow Owls", NamedTextColor.RED));
            return;
        }
        if (mine(p) != null) {
            p.sendMessage(Component.text("Leave your clan first.", NamedTextColor.RED));
            return;
        }
        String tag = args[1];
        String name = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
        String problem = ClanRules.checkTag(tag) != null ? ClanRules.checkTag(tag) : ClanRules.checkName(name);
        if (problem != null) {
            p.sendMessage(Component.text(problem, NamedTextColor.RED));
            return;
        }
        tag = ClanRules.key(tag);
        if (clans.containsKey(tag)) {
            p.sendMessage(Component.text("That tag is taken.", NamedTextColor.RED));
            return;
        }
        double fee = settings.get().fee();
        Money m = money.get();
        if (fee > 0 && (m == null || !m.take(p, fee))) {
            p.sendMessage(Component.text("Starting a clan costs $" + fee() + ".", NamedTextColor.RED));
            return;
        }
        if (!store.create(tag, name, p.getUniqueId(), p.getName(), System.currentTimeMillis())) {
            if (fee > 0 && m != null) {
                m.give(p, fee);
            }
            p.sendMessage(Component.text("That tag or name is taken. You weren't charged.", NamedTextColor.RED));
            return;
        }
        reloadCache();
        Bukkit.broadcast(Component.text(p.getName() + " founded the clan [" + tag + "] " + name + "!", NamedTextColor.GOLD));
    }

    private void invite(Player p, String[] args) {
        ClanStore.Clan c = mine(p);
        if (!isLeader(p, c)) {
            p.sendMessage(Component.text("Only your clan leader can invite.", NamedTextColor.RED));
            return;
        }
        Player target = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
        if (target == null) {
            p.sendMessage(Component.text("Usage: /clan invite <online player>", NamedTextColor.RED));
            return;
        }
        if (memberOf.containsKey(target.getUniqueId())) {
            p.sendMessage(Component.text(target.getName() + " is already in a clan.", NamedTextColor.RED));
            return;
        }
        invites.put(target.getUniqueId(), new Invite(c.tag(), System.currentTimeMillis()));
        p.sendMessage(Component.text("Invited " + target.getName() + ".", NamedTextColor.AQUA));
        target.sendMessage(Component.text(p.getName() + " invited you to [" + c.tag() + "] " + c.name() + ". ", NamedTextColor.AQUA)
                .append(Component.text("[Join]", NamedTextColor.GREEN).clickEvent(ClickEvent.runCommand("/clan join " + c.tag()))));
    }

    private void join(Player p, String[] args) throws SQLException {
        Invite inv = invites.get(p.getUniqueId());
        String wanted = args.length > 1 ? ClanRules.key(args[1]) : inv == null ? null : inv.tag();
        if (inv == null || wanted == null || !inv.tag().equals(wanted)
                || !ClanRules.inviteValid(inv.sent(), System.currentTimeMillis(), settings.get())) {
            p.sendMessage(Component.text("You don't have an invite from that clan (they last " + settings.get().inviteMinutes() + " min).", NamedTextColor.RED));
            return;
        }
        ClanStore.Clan c = clans.get(wanted);
        if (c == null) {
            p.sendMessage(Component.text("That clan doesn't exist any more.", NamedTextColor.RED));
            return;
        }
        if (ClanRules.full(store.members(c.tag()).size(), settings.get())) {
            p.sendMessage(Component.text("That clan is full.", NamedTextColor.RED));
            return;
        }
        if (!store.join(c.tag(), p.getUniqueId(), p.getName())) {
            p.sendMessage(Component.text("Leave your clan first.", NamedTextColor.RED));
            return;
        }
        invites.remove(p.getUniqueId());
        reloadCache();
        toClan(c.tag(), Component.text(p.getName() + " joined the clan!", NamedTextColor.GREEN));
    }

    private void leave(Player p) throws SQLException {
        ClanStore.Clan c = mine(p);
        if (c == null) {
            p.sendMessage(Component.text("You're not in a clan.", NamedTextColor.RED));
            return;
        }
        if (isLeader(p, c) && store.members(c.tag()).size() > 1) {
            p.sendMessage(Component.text("Hand over first with /clan leader <player>, or /clan disband confirm.", NamedTextColor.RED));
            return;
        }
        if (isLeader(p, c)) {
            store.disband(c.tag());
        } else {
            store.leave(p.getUniqueId());
        }
        reloadCache();
        p.sendMessage(Component.text("You left [" + c.tag() + "].", NamedTextColor.AQUA));
        toClan(c.tag(), Component.text(p.getName() + " left the clan.", NamedTextColor.GRAY));
    }

    private void kick(Player p, String[] args) throws SQLException {
        ClanStore.Clan c = mine(p);
        if (!isLeader(p, c) || args.length < 2) {
            p.sendMessage(Component.text("Leaders only: /clan kick <player>", NamedTextColor.RED));
            return;
        }
        for (ClanStore.Member m : store.members(c.tag())) {
            if (m.name().equalsIgnoreCase(args[1]) && !m.uuid().equals(p.getUniqueId())) {
                store.leave(m.uuid());
                reloadCache();
                toClan(c.tag(), Component.text(m.name() + " was kicked from the clan.", NamedTextColor.GRAY));
                Player online = Bukkit.getPlayer(m.uuid());
                if (online != null) {
                    online.sendMessage(Component.text("You were kicked from [" + c.tag() + "].", NamedTextColor.RED));
                }
                return;
            }
        }
        p.sendMessage(Component.text(args[1] + " isn't in your clan.", NamedTextColor.RED));
    }

    private void leader(Player p, String[] args) throws SQLException {
        ClanStore.Clan c = mine(p);
        if (!isLeader(p, c) || args.length < 2) {
            p.sendMessage(Component.text("Leaders only: /clan leader <member>", NamedTextColor.RED));
            return;
        }
        for (ClanStore.Member m : store.members(c.tag())) {
            if (m.name().equalsIgnoreCase(args[1])) {
                store.setLeader(c.tag(), m.uuid());
                reloadCache();
                toClan(c.tag(), Component.text(m.name() + " now leads the clan.", NamedTextColor.GOLD));
                return;
            }
        }
        p.sendMessage(Component.text(args[1] + " isn't in your clan.", NamedTextColor.RED));
    }

    private void disband(Player p, String[] args) throws SQLException {
        ClanStore.Clan c = mine(p);
        if (!isLeader(p, c)) {
            p.sendMessage(Component.text("Only the leader can disband the clan.", NamedTextColor.RED));
            return;
        }
        if (args.length < 2 || !args[1].equalsIgnoreCase("confirm")) {
            p.sendMessage(Component.text("This deletes [" + c.tag() + "] for everyone and the fee isn't refunded. /clan disband confirm", NamedTextColor.GOLD));
            return;
        }
        toClan(c.tag(), Component.text("The clan was disbanded.", NamedTextColor.RED));
        store.disband(c.tag());
        reloadCache();
    }

    private void setHome(Player p) throws SQLException {
        ClanStore.Clan c = mine(p);
        if (!isLeader(p, c)) {
            p.sendMessage(Component.text("Only the leader can set the clan home.", NamedTextColor.RED));
            return;
        }
        Location l = p.getLocation();
        store.setHome(c.tag(), String.format(Locale.ROOT, "%s,%.2f,%.2f,%.2f,%.1f,%.1f",
                l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch()));
        reloadCache();
        p.sendMessage(Component.text("Clan home set.", NamedTextColor.AQUA));
    }

    private void home(Player p) {
        ClanStore.Clan c = mine(p);
        if (c == null || c.home() == null) {
            p.sendMessage(Component.text(c == null ? "You're not in a clan." : "Your clan has no home yet.", NamedTextColor.RED));
            return;
        }
        String[] h = c.home().split(",");
        World w = Bukkit.getWorld(h[0]);
        if (w == null || h.length != 6) {
            p.sendMessage(Component.text("The clan home's world is gone.", NamedTextColor.RED));
            return;
        }
        // /clan is in pvp.blocked-commands-in-combat, so this can't be used to escape a fight.
        p.teleportAsync(new Location(w, Double.parseDouble(h[1]), Double.parseDouble(h[2]), Double.parseDouble(h[3]),
                Float.parseFloat(h[4]), Float.parseFloat(h[5])));
    }

    private void list(Player p) {
        if (clans.isEmpty()) {
            p.sendMessage(Component.text("No clans yet. Start one: /clan create <TAG> <name>", NamedTextColor.AQUA));
            return;
        }
        long counted;
        p.sendMessage(Component.text("Clans:", NamedTextColor.GOLD));
        for (ClanStore.Clan c : clans.values()) {
            counted = memberOf.values().stream().filter(c.tag()::equals).count();
            p.sendMessage(Component.text(" [" + c.tag() + "] " + c.name() + " · " + counted + " members", NamedTextColor.WHITE));
        }
    }

    private void info(Player p, String tagArg) throws SQLException {
        ClanStore.Clan c = tagArg == null ? mine(p) : clans.get(ClanRules.key(tagArg));
        if (c == null) {
            p.sendMessage(Component.text(tagArg == null ? "You're not in a clan. /clan list, or /clan create <TAG> <name> ($" + fee() + ")"
                    : "No clan with that tag.", NamedTextColor.AQUA));
            return;
        }
        List<String> names = new ArrayList<>();
        for (ClanStore.Member m : store.members(c.tag())) {
            names.add(m.uuid().equals(c.leader()) ? m.name() + " (leader)" : m.name());
        }
        p.sendMessage(Component.text("[" + c.tag() + "] " + c.name(), NamedTextColor.GOLD));
        p.sendMessage(Component.text("Members (" + names.size() + "/" + settings.get().maxMembers() + "): " + String.join(", ", names), NamedTextColor.WHITE));
    }

    private boolean chat(Player p, String message) {
        ClanStore.Clan c = mine(p);
        if (c == null || message.isBlank()) {
            p.sendMessage(Component.text(c == null ? "You're not in a clan." : "Usage: /cc <message>", NamedTextColor.RED));
            return true;
        }
        toClan(c.tag(), Component.text("[" + c.tag() + "] ", NamedTextColor.GOLD)
                .append(Component.text(p.getName() + ": ", NamedTextColor.YELLOW))
                .append(Component.text(message, NamedTextColor.WHITE)));
        return true;
    }

    private void toClan(String tag, Component message) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (tag.equals(memberOf.get(online.getUniqueId()))) {
                online.sendMessage(message);
            }
        }
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (command.getName().equalsIgnoreCase("cc")) {
            return List.of();
        }
        if (args.length == 1) {
            return List.of("create", "invite", "join", "leave", "kick", "leader", "disband", "info", "list", "sethome", "home").stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("join") || args[0].equalsIgnoreCase("info"))) {
            return clans.keySet().stream().filter(t -> t.startsWith(args[1].toUpperCase(Locale.ROOT))).toList();
        }
        return null;
    }
}
