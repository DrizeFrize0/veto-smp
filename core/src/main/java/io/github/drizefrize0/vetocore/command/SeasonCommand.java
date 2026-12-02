package io.github.drizefrize0.vetocore.command;

import io.github.drizefrize0.vetocore.season.SeasonInfo;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

/** /season shows the current season and how long until the reset. */
public final class SeasonCommand implements CommandExecutor {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    private final Supplier<SeasonInfo> season;

    public SeasonCommand(Supplier<SeasonInfo> season) {
        this.season = season;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        SeasonInfo info = season.get();
        LocalDate today = LocalDate.now();
        sender.sendMessage(Component.text(info.name(), NamedTextColor.GOLD, TextDecoration.BOLD));
        if (info.isOver(today)) {
            sender.sendMessage(Component.text("This season has ended. The reset is coming soon.", NamedTextColor.YELLOW));
            return true;
        }
        long days = info.daysLeft(today);
        sender.sendMessage(Component.text("Resets on " + DATE.format(info.endDate()) + " (" + days
                + (days == 1 ? " day" : " days") + " left).", NamedTextColor.GRAY));
        return true;
    }
}
