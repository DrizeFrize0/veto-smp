package io.github.drizefrize0.vetocore.command;

import io.github.drizefrize0.vetocore.vote.VetoVote;
import io.github.drizefrize0.vetocore.vote.VoteManager;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * /veto                      show the current vote with clickable options
 * /veto 2                    vote for option 2 (you can change your vote)
 * /veto start A | B | C      open a vote (staff)
 * /veto end                  close it and announce the winner (staff)
 */
public final class VetoCommand implements TabExecutor {

    private static final String ADMIN = "vetocore.veto.admin";

    private final VoteManager votes;

    public VetoCommand(VoteManager votes) {
        this.votes = votes;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            show(sender);
            return true;
        }
        String first = args[0].toLowerCase();
        if (first.equals("start") || first.equals("end")) {
            if (!sender.hasPermission(ADMIN)) {
                sender.sendMessage(Component.text("Only staff can do that.", NamedTextColor.RED));
                return true;
            }
            if (first.equals("start")) {
                start(sender, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
            } else {
                end(sender);
            }
            return true;
        }
        castVote(sender, first);
        return true;
    }

    private void show(CommandSender sender) {
        Optional<VetoVote> vote = votes.current();
        if (vote.isEmpty()) {
            sender.sendMessage(Component.text("No Veto Vote open right now. A new one opens every Sunday.", NamedTextColor.GRAY));
            return;
        }
        VetoVote v = vote.get();
        int mine = sender instanceof Player p ? v.choiceOf(p.getUniqueId()) : 0;
        List<Integer> tally = v.tally();
        sender.sendMessage(Component.text("\ue003 VETO VOTE", NamedTextColor.AQUA, TextDecoration.BOLD)
                .append(Component.text("  pick next week's rule (" + v.totalVotes() + " votes)", NamedTextColor.GRAY)
                        .decoration(TextDecoration.BOLD, false)));
        for (int i = 0; i < v.options().size(); i++) {
            int number = i + 1;
            boolean picked = number == mine;
            TextComponent line = Component.text()
                    .append(Component.text(picked ? " ✔ " : " ▸ ", picked ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY))
                    .append(Component.text("[" + number + "] ", NamedTextColor.GOLD))
                    .append(Component.text(v.options().get(i), NamedTextColor.WHITE))
                    .append(Component.text("  " + tally.get(i), NamedTextColor.GRAY))
                    .clickEvent(ClickEvent.runCommand("/veto " + number))
                    .hoverEvent(HoverEvent.showText(Component.text("Click to vote for this")))
                    .build();
            sender.sendMessage(line);
        }
        sender.sendMessage(Component.text("Click an option or type /veto <number>. You can change your vote.", NamedTextColor.DARK_GRAY));
    }

    private void castVote(CommandSender sender, String arg) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can vote.", NamedTextColor.RED));
            return;
        }
        int option;
        try {
            option = Integer.parseInt(arg);
        } catch (NumberFormatException e) {
            sender.sendMessage(Component.text("Use /veto to see the options, then /veto <number>.", NamedTextColor.RED));
            return;
        }
        try {
            int previous = votes.vote(player.getUniqueId(), option);
            String picked = votes.current().map(v -> v.options().get(option - 1)).orElse("?");
            String verb = previous == 0 ? "Voted for " : previous == option ? "You already voted for " : "Changed your vote to ";
            player.sendMessage(Component.text(verb, NamedTextColor.GREEN).append(Component.text(picked, NamedTextColor.WHITE)));
        } catch (IllegalStateException | IllegalArgumentException e) {
            player.sendMessage(Component.text(e.getMessage(), NamedTextColor.RED));
        }
    }

    private void start(CommandSender sender, String joined) {
        List<String> options = Arrays.stream(joined.split("\\|")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        try {
            votes.start(options);
        } catch (IllegalStateException | IllegalArgumentException e) {
            sender.sendMessage(Component.text(e.getMessage() + ". Example: /veto start Double ore | No phantoms | Keep inventory",
                    NamedTextColor.RED));
            return;
        }
        announceOpen();
    }

    /** Tells everyone a vote is open (staff /veto start and the automatic weekly vote). */
    public static void announceOpen() {
        Bukkit.getServer().sendMessage(Component.text("A new Veto Vote is open! ", NamedTextColor.GOLD, TextDecoration.BOLD)
                .append(Component.text("Type /veto or click here to pick next week's rule.", NamedTextColor.YELLOW)
                        .decoration(TextDecoration.BOLD, false))
                .clickEvent(ClickEvent.runCommand("/veto")));
    }

    private void end(CommandSender sender) {
        Optional<VetoVote> ended = votes.end();
        if (ended.isEmpty()) {
            sender.sendMessage(Component.text("There's no vote open.", NamedTextColor.RED));
            return;
        }
        String winner = announceResult(ended.get());
        sender.sendMessage(Component.text("Remember to switch on \"" + winner + "\" for the week.", NamedTextColor.GRAY));
    }

    /** Shows everyone the winner (chat + title) and returns it. */
    public static String announceResult(VetoVote v) {
        String winner = v.options().get(v.winner() - 1);
        Bukkit.getServer().sendMessage(Component.text("The Veto Vote is closed! ", NamedTextColor.GOLD, TextDecoration.BOLD)
                .append(Component.text("This week: ", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, false))
                .append(Component.text(winner, NamedTextColor.WHITE, TextDecoration.BOLD))
                .append(Component.text(" (" + v.totalVotes() + " votes)", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false)));
        Title title = Title.title(Component.text("VETO VOTE", NamedTextColor.GOLD, TextDecoration.BOLD),
                Component.text("This week: " + winner, NamedTextColor.YELLOW),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofSeconds(1)));
        Bukkit.getOnlinePlayers().forEach(p -> p.showTitle(title));
        return winner;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        List<String> suggestions = new ArrayList<>();
        votes.current().ifPresent(v -> {
            for (int i = 1; i <= v.options().size(); i++) {
                suggestions.add(String.valueOf(i));
            }
        });
        if (sender.hasPermission(ADMIN)) {
            suggestions.add("start");
            suggestions.add("end");
        }
        return suggestions.stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
    }
}
