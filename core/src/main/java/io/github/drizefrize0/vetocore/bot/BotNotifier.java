package io.github.drizefrize0.vetocore.bot;

import com.google.gson.Gson;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Pushes server events (chat, joins, deaths) to the Discord bot. Fire and forget: if the bot is down,
 * events are dropped and the server never waits for it.
 */
public final class BotNotifier {

    private final Gson gson = new Gson();
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final URI endpoint;
    private final String token;
    private final Logger logger;
    private volatile boolean failing;

    /** @param url the bot's event URL, or blank to turn forwarding off */
    public BotNotifier(String url, String token, Logger logger) {
        this.endpoint = url == null || url.isBlank() ? null : URI.create(url.trim());
        this.token = token;
        this.logger = logger;
    }

    public boolean enabled() {
        return endpoint != null;
    }

    public void send(String type, Map<String, ?> data) {
        if (endpoint == null) {
            return;
        }
        String body = gson.toJson(Map.of("type", type, "data", data, "time", System.currentTimeMillis()));
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        client.sendAsync(request, HttpResponse.BodyHandlers.discarding()).whenComplete((response, error) -> {
            boolean ok = error == null && response.statusCode() < 300;
            // Log once when the bot goes down and once when it comes back, not on every chat message.
            if (!ok && !failing) {
                failing = true;
                String reason = error != null ? error.toString() : "HTTP " + response.statusCode();
                logger.warning("Can't reach the Discord bot (" + reason + "). Events are dropped until it's back.");
            } else if (ok && failing) {
                failing = false;
                logger.info("Discord bot is reachable again.");
            }
        });
    }
}
