package io.github.drizefrize0.vetocore.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DiscordTextTest {

    @Test
    void linksAndFilesAreClickable() {
        String file = "https://cdn.discordapp.com/attachments/1/2/a.png?ex=1";
        assertEquals(List.of(
                new DiscordText.Part("see ", null),
                new DiscordText.Part("https://vetosmp.net", "https://vetosmp.net"),
                new DiscordText.Part(" ", null),
                new DiscordText.Part("[image]", file)), DiscordText.split("see https://vetosmp.net [image]", Map.of("[image]", file)));
        assertEquals(List.of(new DiscordText.Part("[image]", null)), DiscordText.split("[image]", Map.of()));
    }

    @Test
    void onlyDiscordsOwnFilesCount() {
        assertTrue(DiscordText.isDiscordFile("https://media.discordapp.net/attachments/1/2/a.png"));
        assertFalse(DiscordText.isDiscordFile("https://evil.example/a.png"));
        assertFalse(DiscordText.isDiscordFile("https://cdn.discordapp.com.evil.example/a.png"));
        assertFalse(DiscordText.isDiscordFile(null));
    }
}
