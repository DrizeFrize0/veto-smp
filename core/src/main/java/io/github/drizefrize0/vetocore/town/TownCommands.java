package io.github.drizefrize0.vetocore.town;

import static io.github.drizefrize0.vetocore.town.TownService.GOLD;
import static io.github.drizefrize0.vetocore.town.TownService.ICE;
import static io.github.drizefrize0.vetocore.town.TownService.button;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * Player commands for the town:
 * <pre>
 * /mayor                          who's mayor, the election, how to take part
 * /mayor run|withdraw|sign|vote|candidates|slogan|rally
 * /mayor announce|tax|weather|time|mansion        (mayor only)
 * /mayor admin appoint|remove|draw|live|end|approve|reject|pending|setmansion   (staff)
 * /veto [rule]                    this month's rules; the mayor vetoes one
 * /laws [suggest name | text] [vote id]           rules in force and player rule ideas
 * /recall [sign|yes|no]           remove the mayor
 * </pre>
 */
public final class TownCommands implements TabExecutor {

    private static final String ADMIN = "vetocore.veto.admin";

    private final TownService service;

    public TownCommands(TownService service) {
        this.service = service;
    }

    private Town town() {
        return service.town();
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        String rest = args.length < 2 ? "" : String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        switch (command.getName()) {
            case "mayor" -> mayor(sender, sub, rest, args);
            case "veto" -> veto(sender, String.join(" ", args));
            case "laws" -> laws(sender, sub, rest);
            case "recall" -> recall(sender, sub);
            default -> {
                return false;
            }
        }
        return true;
    }

    // ---- /mayor ---------------------------------------------------------------------------------

    private void mayor(CommandSender sender, String sub, String rest, String[] args) {
        if (sub.equals("admin")) {
            admin(sender, args);
            return;
        }
        if (sub.isEmpty() || sub.equals("candidates") || sub.equals("info")) {
            overview(sender);
            return;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Players only.");
            return;
        }
        Town.Citizen me = service.citizen(p);
        Instant now = Instant.now();
        switch (sub) {
            case "run" -> service.reply(p, town().run(me, rest, now));
            case "withdraw" -> service.reply(p, town().withdraw(me));
            case "sign" -> service.reply(p, town().sign(me, rest, now));
            case "vote" -> service.reply(p, town().vote(me, rest, now));
            case "slogan" -> service.reply(p, town().slogan(me, rest));
            case "rally" -> service.reply(p, town().rally(me, rest, now));
            case "tax" -> {
                try {
                    service.reply(p, town().setTax(me, Integer.parseInt(rest.replace("%", "").trim())));
                } catch (NumberFormatException e) {
                    p.sendMessage(Component.text("/mayor tax <0-" + 5 + ">", NamedTextColor.RED));
                }
            }
            case "announce" -> {
                String text = Town.clean(rest, 200);
                if (text.isEmpty()) {
                    p.sendMessage(Component.text("/mayor announce <message>", NamedTextColor.RED));
                    return;
                }
                Town.Outcome o = town().mayorAction(me, "announce", service.extras().announceCooldown(), now);
                if (!o.ok()) {
                    service.reply(p, o);
                    return;
                }
                service.handle(List.of(new Happening(Happening.Type.MAYOR_ANNOUNCE, Map.of("name", p.getName(), "message", text))));
            }
            case "weather" -> world(p, me, "weather", rest, now);
            case "time" -> world(p, me, "time", rest, now);
            case "mansion" -> mansion(p);
            default -> help(sender);
        }
    }

    private void world(Player p, Town.Citizen me, String what, String arg, Instant now) {
        World world = Bukkit.getWorlds().get(0);
        Runnable change = switch (what + ":" + arg.toLowerCase(Locale.ROOT).trim()) {
            case "weather:clear", "weather:sun" -> () -> {
                world.setStorm(false);
                world.setThundering(false);
                world.setWeatherDuration(20 * 60 * 20);
            };
            case "weather:rain" -> () -> world.setStorm(true);
            case "time:day" -> () -> world.setTime(1000);
            case "time:night" -> () -> world.setTime(13000);
            default -> null;
        };
        if (change == null) {
            p.sendMessage(Component.text(what.equals("weather") ? "/mayor weather <clear|rain>" : "/mayor time <day|night>", NamedTextColor.RED));
            return;
        }
        Town.Outcome o = town().mayorAction(me, what, service.extras().weatherCooldown(), now);
        if (!o.ok()) {
            service.reply(p, o);
            return;
        }
        change.run();
        service.save();
        Bukkit.getServer().sendMessage(TownText.PREFIX.append(Component.text("Mayor " + p.getName() + " changed the "
                + what + " to " + arg.toLowerCase(Locale.ROOT).trim() + ".", ICE).decoration(TextDecoration.BOLD, false)));
    }

    private void mansion(Player p) {
        if (!town().isMayor(p.getUniqueId().toString()) && !p.hasPermission(ADMIN)) {
            p.sendMessage(Component.text("Only the mayor has the keys to the mansion.", NamedTextColor.RED));
            return;
        }
        Location at = parse(service.extras().mansion());
        if (at == null) {
            p.sendMessage(Component.text("Staff haven't set the mansion yet (/mayor admin setmansion).", NamedTextColor.RED));
            return;
        }
        p.teleportAsync(at);
    }

    private void overview(CommandSender to) {
        Instant now = Instant.now();
        Map<String, Object> snap = town().snapshot(now, false);
        TownState.Mayor mayor = town().state().mayor;
        to.sendMessage(Component.text("━━━━━━ ❄ Town of Veto ━━━━━━", GOLD, TextDecoration.BOLD));
        if (mayor == null) {
            to.sendMessage(Component.text("Mayor: nobody this month. Every new rule goes live.", ICE));
        } else {
            to.sendMessage(Component.text("Mayor: ", ICE).append(Component.text(mayor.name, GOLD, TextDecoration.BOLD))
                    .append(Component.text("  vetoes left " + town().vetoesLeft() + "  ·  auction tax " + town().taxPercent() + "%", NamedTextColor.GRAY)));
        }
        Map<String, Object> e = service.electionInfo(now);
        to.sendMessage(Component.text("Election: " + e.get("text"), ICE));
        int needed = ((Number) e.get("signaturesNeeded")).intValue();
        String phase = String.valueOf(e.get("phase"));
        for (Object o : (List<?>) e.get("candidates")) {
            Map<?, ?> c = (Map<?, ?>) o;
            String name = String.valueOf(c.get("name"));
            Component line = Component.text(" • " + name, NamedTextColor.WHITE)
                    .append(Component.text(" \"" + c.get("slogan") + "\"", NamedTextColor.GRAY))
                    .append(Component.text(phase.equals("voting") ? "  " + c.get("votes") + " votes " : "  " + c.get("signatures") + "/" + needed + " signatures ",
                            NamedTextColor.GRAY));
            if (phase.equals("signatures")) {
                line = line.append(button("[Sign]", "/mayor sign " + name));
            } else if (phase.equals("voting") && Boolean.TRUE.equals(c.get("qualified"))) {
                line = line.append(button("[Vote]", "/mayor vote " + name));
            }
            if (!phase.equals("voting") || Boolean.TRUE.equals(c.get("qualified"))) {
                to.sendMessage(line);
            }
        }
        if (phase.equals("signatures")) {
            to.sendMessage(Component.text("Want the job? ", ICE).append(Component.text("/mayor run <slogan>", GOLD)
                    .clickEvent(ClickEvent.suggestCommand("/mayor run "))));
        }
        long active = town().rules().stream().filter(r -> "active".equals(r.status)).count();
        to.sendMessage(Component.text(active + " rule" + (active == 1 ? "" : "s") + " in force. ", ICE)
                .append(button("[Rules]", "/veto")).append(Component.space()).append(button("[Rule ideas]", "/laws"))
                .append(Component.space()).append(button("[Recall]", "/recall")));
        Object recall = snap.get("recall");
        if (recall instanceof Map<?, ?> r && Boolean.TRUE.equals(r.get("active"))) {
            to.sendMessage(Component.text("⚠ Recall " + r.get("phase") + ": " + ("voting".equals(r.get("phase"))
                    ? r.get("yes") + " yes / " + r.get("no") + " no" : r.get("signatures") + "/" + r.get("needed") + " signatures"), NamedTextColor.RED));
        }
    }

    private static void help(CommandSender to) {
        to.sendMessage(Component.text("/mayor  ·  run <slogan>  ·  sign <name>  ·  vote <name>  ·  slogan <text>  ·  rally <message>  ·  withdraw", ICE));
        to.sendMessage(Component.text("Mayor: announce <msg>  ·  tax <0-5>  ·  weather <clear|rain>  ·  time <day|night>  ·  mansion", GOLD));
    }

    // ---- /mayor admin ---------------------------------------------------------------------------

    private void admin(CommandSender sender, String[] args) {
        if (!sender.hasPermission(ADMIN)) {
            sender.sendMessage(Component.text("Only staff can do that.", NamedTextColor.RED));
            return;
        }
        String sub = args.length < 2 ? "" : args[1].toLowerCase(Locale.ROOT);
        String arg = args.length < 3 ? "" : args[2];
        Instant now = Instant.now();
        switch (sub) {
            case "appoint" -> {
                if (!arg.matches("[A-Za-z0-9_.]{1,16}")) {      // getOfflinePlayerIfCached throws on ""
                    sender.sendMessage(Component.text("Usage: /mayor admin appoint <player>", NamedTextColor.RED));
                    return;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(arg);
                if (target == null || target.getName() == null) {
                    sender.sendMessage(Component.text("Unknown player " + arg, NamedTextColor.RED));
                    return;
                }
                service.handle(town().appoint(target.getUniqueId().toString(), target.getName(), now));
                service.save();
            }
            case "remove" -> {
                service.handle(town().removeMayor());
                service.save();
            }
            case "draw" -> {
                List<Happening> h = town().drawNow(now);
                if (h.isEmpty()) {
                    sender.sendMessage(Component.text("No rule left in the pool this month.", NamedTextColor.RED));
                }
                service.handle(h);
                service.save();
            }
            case "live" -> {
                // Skip the veto window (testing).
                town().rules().stream().filter(r -> r.id.equalsIgnoreCase(arg) && "upcoming".equals(r.status))
                        .findFirst().ifPresentOrElse(r -> {
                            r.liveAt = now.toEpochMilli();
                            service.handle(town().tick(now));
                        }, () -> sender.sendMessage(Component.text("No upcoming rule " + arg, NamedTextColor.RED)));
            }
            case "end" -> {
                TownState.RuleEntry r = town().endRule(arg);
                if (r == null) {
                    sender.sendMessage(Component.text("No rule " + arg + " this month.", NamedTextColor.RED));
                    return;
                }
                if ("active".equals(r.status)) {
                    r.endCommands.forEach(c -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c));
                }
                service.handle(List.of());
                service.save();
                sender.sendMessage(Component.text("Ended " + r.name + ".", NamedTextColor.GREEN));
            }
            case "approve", "reject" -> {
                try {
                    int id = Integer.parseInt(arg.replace("#", ""));
                    String kind = args.length > 3 ? args[3] : TownRule.GOOD;
                    String effect = args.length > 4 ? args[4].toLowerCase(Locale.ROOT) : "";
                    if (!effect.isEmpty() && !RuleEffects.ALL.contains(effect)) {
                        sender.sendMessage(Component.text("Unknown effect. Pick one of: " + String.join(", ", RuleEffects.ALL), NamedTextColor.RED));
                        return;
                    }
                    service.reply(sender, town().moderate(id, sub.equals("approve"), kind, effect, sender.getName()));
                } catch (NumberFormatException e) {
                    sender.sendMessage(Component.text("/mayor admin " + sub + " <id> [good|bad] [effect]", NamedTextColor.RED));
                }
            }
            case "pending" -> {
                List<TownState.Suggestion> pending = town().suggestions("pending");
                if (pending.isEmpty()) {
                    sender.sendMessage(Component.text("No rule ideas waiting.", ICE));
                }
                for (TownState.Suggestion x : pending) {
                    sender.sendMessage(Component.text("#" + x.id + " " + x.name + " - " + x.description + " (by " + x.byName + ") ", ICE)
                            .append(button("[Good]", "/mayor admin approve " + x.id + " good")).append(Component.space())
                            .append(button("[Bad]", "/mayor admin approve " + x.id + " bad")).append(Component.space())
                            .append(button("[Reject]", "/mayor admin reject " + x.id)));
                }
            }
            case "setmansion" -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage("Stand in the mansion and run this in game.");
                    return;
                }
                Location l = p.getLocation();
                String value = l.getWorld().getName() + "," + l.getX() + "," + l.getY() + "," + l.getZ() + "," + l.getYaw() + "," + l.getPitch();
                org.bukkit.plugin.Plugin plugin = Bukkit.getPluginManager().getPlugin("VetoCore");
                if (plugin != null) {
                    plugin.getConfig().set("town.mansion", value);
                    plugin.saveConfig();
                }
                sender.sendMessage(Component.text("Mansion set here. The mayor uses /mayor mansion.", NamedTextColor.GREEN));
            }
            default -> sender.sendMessage(Component.text("/mayor admin appoint <player> | remove | draw | live <rule> | end <rule> | "
                    + "pending | approve <id> <good|bad> [effect] | reject <id> | setmansion", NamedTextColor.RED));
        }
    }

    // ---- /veto ----------------------------------------------------------------------------------

    private void veto(CommandSender sender, String rule) {
        if (!rule.isBlank()) {
            if (!(sender instanceof Player p)) {
                sender.sendMessage("Players only.");
                return;
            }
            service.reply(p, town().veto(service.citizen(p), rule.trim(), Instant.now()));
            return;
        }
        Instant now = Instant.now();
        boolean mayor = sender instanceof Player p && town().isMayor(p.getUniqueId().toString());
        List<TownState.RuleEntry> rules = town().rules();
        sender.sendMessage(Component.text("━━━━━━ This month's rules ━━━━━━", GOLD, TextDecoration.BOLD));
        if (rules.isEmpty()) {
            sender.sendMessage(Component.text("No rules yet. A new one drops every week.", ICE));
        }
        for (TownState.RuleEntry r : rules) {
            NamedTextColor colour = TownRule.BAD.equals(r.kind) ? NamedTextColor.RED : NamedTextColor.GREEN;
            String status = switch (r.status) {
                case "upcoming" -> "starts in " + TownCalendar.left(Instant.ofEpochMilli(r.liveAt), now);
                case "active" -> "in force";
                case "vetoed" -> "VETOED";
                default -> r.status;
            };
            Component line = Component.text(" • ", NamedTextColor.GRAY)
                    .append(Component.text(r.name, colour).decoration(TextDecoration.STRIKETHROUGH, "vetoed".equals(r.status))
                            .hoverEvent(HoverEvent.showText(Component.text(r.description + (r.suggestedBy == null ? "" : "\nIdea by " + r.suggestedBy)))))
                    .append(Component.text("  " + r.kind + " · " + status + " ", NamedTextColor.GRAY));
            if (mayor && "upcoming".equals(r.status)) {
                line = line.append(button("[VETO]", "/veto " + r.id));
            }
            sender.sendMessage(line);
        }
        TownState.Mayor m = town().state().mayor;
        sender.sendMessage(Component.text(m == null ? "No mayor this month: nothing can be vetoed."
                : "Mayor " + m.name + " has " + town().vetoesLeft() + " veto" + (town().vetoesLeft() == 1 ? "" : "es") + " left.", ICE));
    }

    // ---- /laws ----------------------------------------------------------------------------------

    private void laws(CommandSender sender, String sub, String rest) {
        if (sub.equals("suggest") || sub.equals("vote")) {
            if (!(sender instanceof Player p)) {
                sender.sendMessage("Players only.");
                return;
            }
            Town.Citizen me = service.citizen(p);
            if (sub.equals("suggest")) {
                String[] parts = rest.split("\\|", 2);
                service.reply(p, town().suggest(me, parts[0], parts.length > 1 ? parts[1] : "", Instant.now()));
            } else {
                try {
                    service.reply(p, town().suggestionVote(me, Integer.parseInt(rest.replace("#", "").trim())));
                } catch (NumberFormatException e) {
                    p.sendMessage(Component.text("/laws vote <number>", NamedTextColor.RED));
                }
            }
            return;
        }
        sender.sendMessage(Component.text("━━━━━━ Rule ideas ━━━━━━", GOLD, TextDecoration.BOLD));
        List<TownState.Suggestion> open = town().suggestions("approved");
        if (open.isEmpty()) {
            sender.sendMessage(Component.text("No ideas up for votes yet.", ICE));
        }
        String me = sender instanceof Player p ? p.getUniqueId().toString() : "";
        for (TownState.Suggestion x : open) {
            boolean mine = x.votes.contains(me);
            sender.sendMessage(Component.text(" #" + x.id + " ", NamedTextColor.GRAY)
                    .append(Component.text(x.name, TownRule.BAD.equals(x.kind) ? NamedTextColor.RED : NamedTextColor.GREEN)
                            .hoverEvent(HoverEvent.showText(Component.text(x.description + "\nIdea by " + x.byName))))
                    .append(Component.text("  " + x.votes.size() + " votes ", NamedTextColor.GRAY))
                    .append(button(mine ? "[Unvote]" : "[Vote]", "/laws vote " + x.id)));
        }
        sender.sendMessage(Component.text("The top idea becomes the second rule of next month. ", ICE)
                .append(Component.text("[Suggest one]", GOLD, TextDecoration.BOLD)
                        .clickEvent(ClickEvent.suggestCommand("/laws suggest Name | what it does"))));
    }

    // ---- /recall --------------------------------------------------------------------------------

    private void recall(CommandSender sender, String sub) {
        if (sub.isEmpty()) {
            TownState.Recall r = town().state().recall;
            TownState.Mayor m = town().state().mayor;
            if (m == null) {
                sender.sendMessage(Component.text("There's no mayor to recall.", ICE));
            } else if (r == null) {
                sender.sendMessage(Component.text("Unhappy with Mayor " + m.name + "? Start a recall petition: ", ICE)
                        .append(button("[Sign]", "/recall sign")));
            } else if ("petition".equals(r.phase)) {
                sender.sendMessage(Component.text("Recall petition against " + m.name + ": " + r.signers.size() + " signatures, ends in "
                        + TownCalendar.left(Instant.ofEpochMilli(r.endsAt), Instant.now()) + " ", ICE).append(button("[Sign]", "/recall sign")));
            } else {
                sender.sendMessage(Component.text("Recall vote against " + m.name + ": " + r.yes.size() + " yes, " + r.no.size()
                        + " no. Ends in " + TownCalendar.left(Instant.ofEpochMilli(r.endsAt), Instant.now()) + " ", ICE)
                        .append(button("[Yes]", "/recall yes")).append(Component.space()).append(button("[No]", "/recall no")));
            }
            return;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Players only.");
            return;
        }
        Town.Citizen me = service.citizen(p);
        switch (sub) {
            case "sign", "start" -> service.reply(p, town().recallSign(me, Instant.now()));
            case "yes" -> service.reply(p, town().recallVote(me, true, Instant.now()));
            case "no" -> service.reply(p, town().recallVote(me, false, Instant.now()));
            default -> p.sendMessage(Component.text("/recall [sign|yes|no]", NamedTextColor.RED));
        }
    }

    // ---- Tab completion -------------------------------------------------------------------------

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        List<String> options = new ArrayList<>();
        switch (command.getName()) {
            case "mayor" -> {
                if (args.length == 1) {
                    options.addAll(List.of("run", "sign", "vote", "candidates", "slogan", "rally", "withdraw", "announce", "tax", "weather", "time", "mansion"));
                    if (sender.hasPermission(ADMIN)) {
                        options.add("admin");
                    }
                } else if (args.length == 2 && List.of("sign", "vote").contains(args[0].toLowerCase(Locale.ROOT))) {
                    town().state().candidates.values().forEach(c -> options.add(c.name));
                } else if (args.length == 2 && args[0].equalsIgnoreCase("weather")) {
                    options.addAll(List.of("clear", "rain"));
                } else if (args.length == 2 && args[0].equalsIgnoreCase("time")) {
                    options.addAll(List.of("day", "night"));
                } else if (args.length == 2 && args[0].equalsIgnoreCase("admin") && sender.hasPermission(ADMIN)) {
                    options.addAll(List.of("appoint", "remove", "draw", "live", "end", "pending", "approve", "reject", "setmansion"));
                } else if (args.length == 3 && args[0].equalsIgnoreCase("admin") && List.of("live", "end").contains(args[1].toLowerCase(Locale.ROOT))) {
                    town().rules().forEach(r -> options.add(r.id));
                } else if (args.length == 4 && args[0].equalsIgnoreCase("admin") && args[1].equalsIgnoreCase("approve")) {
                    options.addAll(List.of("good", "bad"));
                } else if (args.length == 5 && args[0].equalsIgnoreCase("admin") && args[1].equalsIgnoreCase("approve")) {
                    options.addAll(RuleEffects.ALL);
                }
            }
            case "veto" -> {
                if (args.length == 1) {
                    town().rules().stream().filter(r -> "upcoming".equals(r.status)).forEach(r -> options.add(r.id));
                }
            }
            case "laws" -> {
                if (args.length == 1) {
                    options.addAll(List.of("suggest", "vote"));
                } else if (args.length == 2 && args[0].equalsIgnoreCase("vote")) {
                    town().suggestions("approved").forEach(x -> options.add(Integer.toString(x.id)));
                }
            }
            case "recall" -> {
                if (args.length == 1) {
                    options.addAll(List.of("sign", "yes", "no"));
                }
            }
            default -> {
            }
        }
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(last)).toList();
    }

    static Location parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String[] p = value.split(",");
        try {
            World w = Bukkit.getWorld(p[0].trim());
            if (w == null) {
                return null;
            }
            return new Location(w, Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]),
                    p.length > 4 ? Float.parseFloat(p[4]) : 0, p.length > 5 ? Float.parseFloat(p[5]) : 0);
        } catch (RuntimeException e) {
            return null;
        }
    }

}
