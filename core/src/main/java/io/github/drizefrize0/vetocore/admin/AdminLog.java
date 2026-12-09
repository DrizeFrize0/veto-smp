package io.github.drizefrize0.vetocore.admin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** Appends one line per /admin click to plugins/VetoCore/admin-log.txt, so every staff action can be checked later. */
public final class AdminLog {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'").withZone(ZoneOffset.UTC);

    private final Path file;

    public AdminLog(Path file) {
        this.file = file;
    }

    public static String line(Instant when, String staff, String command) {
        // Strip line breaks so one entry can never fake a second one.
        return TIME.format(when) + " | " + clean(staff) + " | /" + clean(command);
    }

    private static String clean(String text) {
        return text.replaceAll("[\\r\\n]", " ");
    }

    public synchronized void write(String staff, String command) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, line(Instant.now(), staff, command) + System.lineSeparator(), StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }
}
