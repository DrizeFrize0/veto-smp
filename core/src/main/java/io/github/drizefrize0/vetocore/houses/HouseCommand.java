package io.github.drizefrize0.vetocore.houses;

import io.github.drizefrize0.vetocore.menu.Menu;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** /house: rent a spawn house, pay, let friends build, keep people out. Staff see and end every rental. */
public final class HouseCommand implements TabExecutor {

    static final String ADMIN = "vetocore.house.admin";

    private static final List<String> PLAYER = List.of("list", "info", "rent", "unrent", "trust", "untrust", "ban", "unban", "type", "pay", "collect", "help");
    private static final List<String> OWNER_ONLY = List.of("unrent", "trust", "untrust", "ban", "unban", "type", "pay");
    private static final List<String> STAFF = List.of("rentals", "evict", "reset", "tp");

    private final Houses houses;
    private final BooleanSupplier packBackgrounds;

    public HouseCommand(Houses houses, BooleanSupplier packBackgrounds) {
        this.houses = houses;
        this.packBackgrounds = packBackgrounds;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        String sub = args.length == 0 ? "list" : args[0].toLowerCase(Locale.ROOT);
        if (STAFF.contains(sub) && sender.hasPermission(ADMIN)) {
            staff(sender, sub, args);
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("From the console: /house rentals | evict <house> [confirm] | reset <house> [confirm]");
            return true;
        }
        if (houses.all().isEmpty()) {
            bad(player, "There are no houses to rent right now.");
            return true;
        }
        switch (sub) {
            case "list" -> menu(player);
            case "info" -> info(player, args.length > 1 ? args[1] : null);
            case "rent" -> rent(player, args);
            case "collect" -> say(player, houses.collect(player));
            case "unrent", "pay", "type", "trust", "untrust", "ban", "unban" -> owner(player, sub, args);
            default -> help(player);
        }
        return true;
    }

    // --- players ---------------------------------------------------------------------------------------------

    private void menu(Player player) {
        Menu menu = new Menu(6, "Spawn houses", packBackgrounds.getAsBoolean());
        HouseRules.Settings s = houses.settings();
        // One row per side and floor, in the order of houses.yml.
        Map<String, Integer> rows = new LinkedHashMap<>();
        Map<String, Integer> used = new LinkedHashMap<>();
        for (HouseSpec h : houses.all()) {
            String group = h.id().replaceAll("-?\\d+$", "") + "/" + h.tier();
            int row = rows.computeIfAbsent(group, g -> rows.size() + 1);
            int column = used.merge(group, 1, Integer::sum);
            if (row > 4 || column > 7) {
                continue;
            }
            Rental r = houses.rental(h.id());
            boolean mine = r != null && r.owner.equals(player.getUniqueId());
            List<String> lore = new ArrayList<>();
            if (!h.feature().isEmpty()) {
                lore.add(h.feature());
            }
            lore.add(r == null ? "Free: " + HouseRules.money(s.price(h)) + " a " + HouseRules.periodName(s.period())
                    : (mine ? "Yours: " : r.ownerName + ": ") + r.type.label);
            lore.addAll(List.of("", "Click for details"));
            menu.set(row * 9 + column, r == null ? Material.OAK_DOOR : Material.valueOf(r.type.icon), h.label(), lore, p -> {
                p.closeInventory();
                p.performCommand("house info " + h.id());
            });
        }
        menu.open(player);
    }

    private void info(Player player, String id) {
        HouseSpec h = id == null ? houses.at(player.getLocation()) : houses.spec(id.toLowerCase(Locale.ROOT));
        if (h == null && id == null) {
            List<HouseSpec> mine = houses.ownedBy(player.getUniqueId());
            h = mine.isEmpty() ? null : mine.get(0);
        }
        if (h == null) {
            bad(player, id == null ? "Stand in a house, or pick one: /house list" : "There's no house called " + id + ". See /house list");
            return;
        }
        Rental r = houses.rental(h.id());
        HouseRules.Settings s = houses.settings();
        line(player, "🏠 " + h.label() + " (" + h.id() + ")", NamedTextColor.AQUA);
        if (!h.feature().isEmpty()) {
            line(player, h.feature(), NamedTextColor.WHITE);
        }
        if (r == null) {
            line(player, "Free. " + HouseRules.money(s.price(h)) + " a " + HouseRules.periodName(s.period())
                    + ", taken from your balance by itself. Room inside: " + h.width() + " x " + h.length() + ", " + h.height() + " high.", NamedTextColor.GRAY);
            String problem = houses.problem(player, h);
            player.sendMessage(problem != null ? Component.text(problem, NamedTextColor.RED) : button("[Rent it]", "/house rent " + h.id()));
            return;
        }
        boolean seesAll = r.owner.equals(player.getUniqueId()) || player.hasPermission(ADMIN);
        line(player, r.type.label + ", rented by " + r.ownerName + ".", NamedTextColor.GRAY);
        if (!seesAll) {
            return;
        }
        Instant now = Instant.now();
        line(player, now.isBefore(r.paidUntil) ? "Next rent (" + HouseRules.money(s.price(h)) + ") in " + HouseRules.left(Duration.between(now, r.paidUntil)) + "."
                : "Rent is due. The house empties in " + HouseRules.left(Duration.between(now, r.paidUntil.plus(s.grace()))) + ".",
                now.isBefore(r.paidUntil) ? NamedTextColor.GRAY : NamedTextColor.RED);
        line(player, "Can build: " + names(r.trusted), NamedTextColor.GRAY);
        line(player, "Banned: " + names(r.banned), NamedTextColor.GRAY);
    }

    private static String names(Map<UUID, String> players) {
        return players.isEmpty() ? "nobody" : String.join(", ", players.values());
    }

    private void rent(Player player, String[] args) {
        HouseSpec h = args.length > 1 ? houses.spec(args[1].toLowerCase(Locale.ROOT)) : houses.at(player.getLocation());
        if (h == null) {
            bad(player, args.length > 1 ? "There's no house called " + args[1] + ". See /house list" : "Which one? /house list");
            return;
        }
        String problem = houses.problem(player, h);
        if (problem != null) {
            bad(player, problem);
            return;
        }
        if (!confirmed(args, 2)) {
            HouseRules.Settings s = houses.settings();
            line(player, "Rent " + h.label() + " for " + HouseRules.money(s.price(h)) + " a " + HouseRules.periodName(s.period()) + "? "
                    + "If you can't pay, you have " + HouseRules.left(s.grace()) + " to fix it before the house empties.", NamedTextColor.AQUA);
            player.sendMessage(button("[Yes, rent it]", "/house rent " + h.id() + " confirm"));
            return;
        }
        say(player, houses.rent(player, h));
    }

    private void owner(Player player, String sub, String[] args) {
        List<HouseSpec> mine = houses.ownedBy(player.getUniqueId());
        if (mine.isEmpty()) {
            bad(player, "You don't rent a house. See the free ones: /house list");
            return;
        }
        HouseSpec here = houses.at(player.getLocation());
        HouseSpec h = mine.size() == 1 ? mine.get(0) : mine.contains(here) ? here : null;
        if (h == null) {
            bad(player, "You rent more than one house. Stand in the one you mean.");
            return;
        }
        if (sub.equals("unrent")) {
            if (!confirmed(args, 1)) {
                line(player, "Leave " + h.label() + "? You don't get rent back. Everything you put inside goes to /house collect.", NamedTextColor.GOLD);
                player.sendMessage(button("[Yes, leave]", "/house unrent confirm"));
                return;
            }
            say(player, houses.end(h));
        } else if (sub.equals("pay")) {
            say(player, houses.payAhead(player, h));
        } else if (sub.equals("type")) {
            HouseType type = args.length < 2 ? null : HouseType.of(args[1]);
            if (type == null) {
                line(player, "What is " + h.label() + " for? It shows on the board by your door.", NamedTextColor.AQUA);
                for (HouseType t : HouseType.values()) {
                    player.sendMessage(button("[" + t.label + "] ", "/house type " + t.id())
                            .append(Component.text(t.hint, NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false)));
                }
                return;
            }
            say(player, houses.setType(h, type));
        } else if (args.length < 2) {
            bad(player, "Who? /house " + sub + " <name>");
        } else {
            role(player, h, sub, args[1]);
        }
    }

    private void role(Player player, HouseSpec h, String sub, String name) {
        Rental r = houses.rental(h.id());
        boolean removing = sub.equals("untrust") || sub.equals("unban");
        if (removing) {
            Map<UUID, String> from = sub.equals("untrust") ? r.trusted : r.banned;
            for (Map.Entry<UUID, String> e : List.copyOf(from.entrySet())) {
                if (e.getValue().equalsIgnoreCase(name)) {
                    say(player, houses.setRole(h, e.getKey(), e.getValue(), null),
                            e.getValue() + (sub.equals("untrust") ? " can't build in your house any more." : " can come in again."));
                    return;
                }
            }
            bad(player, name + (sub.equals("untrust") ? " isn't trusted in your house." : " isn't banned from your house."));
            return;
        }
        OfflinePlayer other = Bukkit.getPlayerExact(name);
        if (other == null) {
            other = Bukkit.getOfflinePlayerIfCached(name);
        }
        if (other == null || other.getName() == null) {
            bad(player, "Nobody called " + name + " has played here.");
            return;
        }
        if (other.getUniqueId().equals(player.getUniqueId())) {
            bad(player, "That's you.");
            return;
        }
        boolean trust = sub.equals("trust");
        if (trust && !r.trusted.containsKey(other.getUniqueId()) && r.trusted.size() >= houses.settings().maxTrusted()) {
            bad(player, "You can trust " + houses.settings().maxTrusted() + " players at most.");
            return;
        }
        Houses.Result result = houses.setRole(h, other.getUniqueId(), other.getName(), trust ? "trusted" : "banned");
        say(player, result, other.getName() + (trust ? " can now build and open chests in your house. Undo: /house untrust "
                : " can't come into your house any more. Undo: /house unban ") + other.getName());
        if (trust && result.ok() && other.getPlayer() != null) {
            line(other.getPlayer(), "🏠 " + player.getName() + " lets you build in " + h.label() + ".", NamedTextColor.AQUA);
        }
    }

    private void help(Player player) {
        line(player, "🏠 Spawn houses", NamedTextColor.AQUA);
        for (String text : List.of("/house list - all houses and prices", "/house rent <house> - rent one", "/house trust | untrust <name> - who can build with you",
                "/house ban | unban <name> - who can't come in", "/house type - shop, clan office, campaign HQ, games room, gallery, lounge", "/house pay - pay ahead", "/house unrent - leave", "/house collect - your things from an old house")) {
            line(player, text, NamedTextColor.GRAY);
        }
    }

    // --- staff -----------------------------------------------------------------------------------------------

    private void staff(CommandSender sender, String sub, String[] args) {
        if (sub.equals("rentals")) {
            int count = 0;
            for (HouseSpec h : houses.all()) {
                Rental r = houses.rental(h.id());
                if (r != null) {
                    count++;
                    sender.sendMessage(Component.text(h.id() + ": " + r.ownerName + (r.leaving ? ", emptying" : ", paid until " + r.paidUntil.toString().substring(0, 10))
                            + ", trusted: " + names(r.trusted) + ", banned: " + names(r.banned), NamedTextColor.GRAY));
                }
            }
            sender.sendMessage(Component.text(count + " of " + houses.all().size() + " houses are rented.", NamedTextColor.AQUA));
            return;
        }
        HouseSpec h = args.length > 1 ? houses.spec(args[1].toLowerCase(Locale.ROOT)) : null;
        if (h == null) {
            sender.sendMessage(Component.text("Usage: /house " + sub + " <house>. Names: /house list", NamedTextColor.RED));
            return;
        }
        if (sub.equals("tp")) {
            if (sender instanceof Player p) {
                p.teleport(houses.inside(h));
            }
            return;
        }
        if (!confirmed(args, 2)) {
            sender.sendMessage(Component.text(sub.equals("evict") ? "This ends the rental of " + h.label() + " with no refund. The renter's things go to their /house collect. "
                    : "This puts the furniture of " + h.label() + " back to how it was before the last renter. ", NamedTextColor.GOLD)
                    .append(button("[Do it]", "/house " + sub + " " + h.id() + " confirm")));
            return;
        }
        Rental r = houses.rental(h.id());
        say(sender, sub.equals("evict") ? houses.end(h) : houses.reset(h));
        if (r != null && sub.equals("evict")) {
            Bukkit.getLogger().info("[VetoCore] " + sender.getName() + " evicted " + r.ownerName + " from house " + h.id());
            Player owner = Bukkit.getPlayer(r.owner);
            if (owner != null) {
                line(owner, "🏠 Staff ended your rental of " + h.label() + ". Your things wait in /house collect.", NamedTextColor.RED);
            }
        }
    }

    // --- small things -------------------------------------------------------------------------------------------

    private static boolean confirmed(String[] args, int at) {
        return args.length > at && args[at].equalsIgnoreCase("confirm");
    }

    private static Component button(String text, String command) {
        return Component.text(text, NamedTextColor.GREEN, TextDecoration.BOLD).clickEvent(ClickEvent.runCommand(command));
    }

    private static void line(CommandSender to, String text, NamedTextColor color) {
        to.sendMessage(Component.text(text, color));
    }

    private static void bad(Player player, String text) {
        line(player, text, NamedTextColor.RED);
    }

    private static void say(CommandSender to, Houses.Result result) {
        line(to, result.message(), result.ok() ? NamedTextColor.GREEN : NamedTextColor.RED);
    }

    private static void say(Player to, Houses.Result result, String okText) {
        say(to, result.ok() ? Houses.Result.ok(okText) : result);
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        boolean staff = sender.hasPermission(ADMIN);
        List<HouseSpec> mine = sender instanceof Player p ? houses.ownedBy(p.getUniqueId()) : List.of();
        Stream<String> options = Stream.empty();
        if (args.length == 1) {
            List<String> all = new ArrayList<>(PLAYER);
            if (mine.isEmpty()) {
                all.removeAll(OWNER_ONLY);
            }
            if (staff) {
                all.addAll(STAFF);
            }
            options = all.stream();
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            options = switch (sub) {
                case "info" -> houses.all().stream().map(HouseSpec::id);
                case "rent" -> houses.all().stream().map(HouseSpec::id).filter(id -> houses.rental(id) == null);
                case "evict", "reset", "tp" -> staff ? houses.all().stream().map(HouseSpec::id) : Stream.empty();
                case "trust", "ban" -> mine.isEmpty() ? Stream.empty() : Bukkit.getOnlinePlayers().stream()
                        .filter(p -> !p.equals(sender) && (!(sender instanceof Player s) || s.canSee(p))).map(Player::getName);
                case "type" -> mine.isEmpty() ? Stream.empty() : Stream.of(HouseType.values()).map(HouseType::id);
                case "untrust" -> mine.stream().flatMap(h -> houses.rental(h.id()).trusted.values().stream());
                case "unban" -> mine.stream().flatMap(h -> houses.rental(h.id()).banned.values().stream());
                default -> Stream.empty();
            };
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.filter(o -> o.toLowerCase(Locale.ROOT).startsWith(typed)).distinct().sorted().toList();
    }
}
