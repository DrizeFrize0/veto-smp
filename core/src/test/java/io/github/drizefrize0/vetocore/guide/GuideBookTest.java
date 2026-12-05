package io.github.drizefrize0.vetocore.guide;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class GuideBookTest {

    @Test
    void parsesTheRealInfoFile() throws Exception {
        String text = Files.readString(Path.of("../infra/server/essentials/info.txt"));
        List<GuideBook.Chapter> chapters = GuideBook.parse(text);
        assertEquals("start", chapters.get(0).key());
        assertEquals("Your first 10 minutes", chapters.get(0).title());
        GuideBook.Book book = GuideBook.build("Veto SMP guide", chapters);
        assertEquals(2, book.sections().get(0).firstPage());
        for (String page : book.pages()) {
            assertTrue(page.split("\n").length <= GuideBook.LINES_PER_PAGE);
            for (String line : page.split("\n")) {
                assertTrue(GuideBook.strip(line).length() <= 30, line); // only one very long word may overflow
            }
        }
        // a book has at most 100 pages
        assertTrue(book.pages().size() <= 100);
    }

    @Test
    void wrapsAndKeepsColour() {
        List<String> lines = GuideBook.wrap("&8Walk out of spawn and find a spot to build.", 19);
        assertTrue(lines.size() > 1);
        assertTrue(lines.get(1).startsWith("&8"));
    }

    @Test
    void darkensColoursForPaper() {
        assertEquals("&3/sethome &8and &0go", GuideBook.onPaper("&b/sethome &7and &fgo"));
        assertFalse(GuideBook.onPaper("&b").contains("&b"));
        assertEquals("&1Legend &8(200h)", GuideBook.onPaper("&#FFB300Legend &7(200h)"));
        assertEquals("Legend", GuideBook.strip("&#FFB300Legend"));
    }

    @Test
    void skipsCommentsAndIntro() {
        List<GuideBook.Chapter> c = GuideBook.parse("# comment\nIntro\n#a\n&b&lTitle A\nline\n#b\n\n&lB\n");
        assertEquals(2, c.size());
        assertEquals("Title A", c.get(0).title());
        assertEquals(List.of("line"), c.get(0).lines());
        assertEquals("B", c.get(1).title());
    }
}
