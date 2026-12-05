package io.github.drizefrize0.vetocore.guide;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns EssentialsX's info.txt (the /info pages) into written-book pages for /guide.
 * Plain Java, no Bukkit, so it can be tested without a server.
 *
 * Book pages are small: about 19 characters a line and 14 lines a page. Each chapter starts on a
 * new page. Chat colours are made darker, because white and light grey can't be read on paper.
 */
public final class GuideBook {

    public static final int LINE_WIDTH = 19;
    public static final int LINES_PER_PAGE = 14;
    private static final Pattern CHAPTER = Pattern.compile("^#([\\w-]+)\\s*$");
    private static final Pattern CODE = Pattern.compile("&#[0-9a-fA-F]{6}|&[0-9a-fk-or]");
    private static final Pattern HEX = Pattern.compile("&#[0-9a-fA-F]{6}");
    private static final Map<Character, Character> ON_PAPER = Map.of(
            'f', '0', '7', '8', 'b', '3', 'a', '2', 'e', '6', 'c', '4', 'd', '5');

    public record Chapter(String key, String title, List<String> lines) {
    }

    /** A chapter's pages (legacy & codes) and the page number (1-based) it starts on in the book. */
    public record Section(Chapter chapter, int firstPage) {
    }

    public record Book(String title, List<String> pages, List<Section> sections) {
    }

    private GuideBook() {
    }

    /** Splits info.txt into chapters. Lines before the first "#name" are the intro and are not shown in the book. */
    public static List<Chapter> parse(String text) {
        List<Chapter> chapters = new ArrayList<>();
        String key = null;
        List<String> lines = new ArrayList<>();
        for (String raw : text.split("\\r?\\n", -1)) {
            Matcher m = CHAPTER.matcher(raw);
            if (m.matches()) {
                if (key != null) {
                    chapters.add(chapter(key, lines));
                }
                key = m.group(1).toLowerCase();
                lines = new ArrayList<>();
            } else if (!raw.startsWith("#") && key != null) {
                lines.add(raw);
            }
        }
        if (key != null) {
            chapters.add(chapter(key, lines));
        }
        return chapters;
    }

    private static Chapter chapter(String key, List<String> lines) {
        List<String> body = new ArrayList<>(lines);
        while (!body.isEmpty() && body.get(0).isBlank()) {
            body.remove(0);
        }
        String title = body.isEmpty() ? key : strip(body.remove(0));
        while (!body.isEmpty() && body.get(body.size() - 1).isBlank()) {
            body.remove(body.size() - 1);
        }
        return new Chapter(key, title.isBlank() ? key : title, body);
    }

    public static String strip(String s) {
        return CODE.matcher(s).replaceAll("").trim();
    }

    /** Swaps light chat colours for dark ones that show on a book page. */
    public static String onPaper(String text) {
        // Hex colours (rank colours) are mostly pale: show them as dark blue on paper.
        String s = HEX.matcher(text).replaceAll("&1");
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            out.append(c);
            if (c == '&' && i + 1 < s.length()) {
                char code = s.charAt(i + 1);
                out.append(ON_PAPER.getOrDefault(code, code));
                i++;
            }
        }
        return out.toString();
    }

    /** Word-wraps one line to the book width, carrying the active colour onto the next line. */
    public static List<String> wrap(String line, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int visible = 0;
        String colour = "";
        for (String word : line.split(" ")) {
            int len = strip(word).length();
            if (visible > 0 && visible + 1 + len > width) {
                out.add(current.toString());
                current = new StringBuilder(colour);
                visible = 0;
            }
            if (visible > 0) {
                current.append(' ');
                visible++;
            }
            current.append(word);
            visible += len;
            Matcher m = CODE.matcher(word);
            while (m.find()) {
                char code = m.group().charAt(1);
                colour = (code >= 'k' && code <= 'o') ? colour + m.group() : m.group();
            }
        }
        if (visible > 0 || out.isEmpty()) {
            out.add(current.toString());
        }
        return out;
    }

    /**
     * Page 1 is the contents (filled in by the command with clickable links); chapters follow.
     * Returned pages use legacy & codes, already darkened for paper.
     */
    public static Book build(String title, List<Chapter> chapters) {
        List<String> pages = new ArrayList<>();
        List<Section> sections = new ArrayList<>();
        pages.add(""); // contents placeholder
        for (Chapter c : chapters) {
            sections.add(new Section(c, pages.size() + 1));
            List<String> lines = new ArrayList<>();
            lines.add("&1&l" + c.title());
            lines.add("");
            for (String l : c.lines()) {
                lines.addAll(wrap(onPaper(l), LINE_WIDTH));
            }
            for (int i = 0; i < lines.size(); i += LINES_PER_PAGE) {
                pages.add(String.join("\n", lines.subList(i, Math.min(lines.size(), i + LINES_PER_PAGE))));
            }
        }
        return new Book(title, pages, sections);
    }
}
