package io.github.drizefrize0.vetocore.guide;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * /guide opens the server guide as a book. It reads EssentialsX's info.txt (the same pages as
 * /info and the Discord #guide), so there is only one guide to keep up to date.
 */
public final class GuideCommand implements CommandExecutor {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private final Supplier<Path> file;

    public GuideCommand(Supplier<Path> file) {
        this.file = file;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can open the guide book. Use /info.");
            return true;
        }
        List<GuideBook.Chapter> chapters;
        try {
            chapters = GuideBook.parse(Files.readString(file.get()));
        } catch (IOException e) {
            player.sendMessage(Component.text("The guide isn't set up yet. Try /info.", NamedTextColor.RED));
            return true;
        }
        if (chapters.isEmpty()) {
            player.sendMessage(Component.text("The guide is empty. Try /info.", NamedTextColor.RED));
            return true;
        }
        GuideBook.Book built = GuideBook.build("Veto SMP guide", chapters);
        List<Component> pages = new ArrayList<>();
        pages.add(contents(built));
        for (String page : built.pages().subList(1, built.pages().size())) {
            pages.add(LEGACY.deserialize(page));
        }
        player.openBook(Book.book(Component.text(built.title()), Component.text("Veto SMP"), pages));
        return true;
    }

    /** Page 1: a clickable list of chapters. Up to 12 fit; the rest are still reachable by turning pages. */
    private static Component contents(GuideBook.Book book) {
        Component page = Component.text("❄ Veto SMP guide", NamedTextColor.DARK_BLUE, TextDecoration.BOLD)
                .append(Component.newline())
                .append(Component.text("Click a page:", NamedTextColor.DARK_GRAY).decoration(TextDecoration.BOLD, false))
                .append(Component.newline());
        for (GuideBook.Section s : book.sections().subList(0, Math.min(12, book.sections().size()))) {
            page = page.append(Component.newline()).append(
                    Component.text("› " + s.chapter().title(), NamedTextColor.DARK_AQUA)
                            .decoration(TextDecoration.BOLD, false)
                            .clickEvent(ClickEvent.changePage(s.firstPage()))
                            .hoverEvent(HoverEvent.showText(Component.text("Go to page " + s.firstPage()))));
        }
        return page;
    }
}
