package io.github.drizefrize0.vetocore.api;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.drizefrize0.vetocore.link.LinkService;
import io.github.drizefrize0.vetocore.link.LinkStore;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/**
 * Local HTTP API the Discord bot calls. Every request needs "Authorization: Bearer <api.token>".
 *
 * <pre>
 * GET    /api/health                      -> {"ok":true}
 * GET    /api/players                     -> {"online":n,"max":n,"players":[{"name","uuid"}]}
 * GET    /api/link?discordId=… | ?uuid=…  -> the link, or 404
 * POST   /api/link   {"code","discordId"} -> 200 link | 404 invalid_code | 409 discord_taken
 * DELETE /api/link?discordId=…            -> 200 removed link, or 404
 * POST   /api/chat   {"author","message"} -> 204, shows "[Discord] author: message" in game
 * </pre>
 */
public final class ApiServer {

    private static final int MAX_BODY_BYTES = 8 * 1024;

    private final Plugin plugin;
    private final LinkService links;
    private final String token;
    private final Gson gson = new Gson();
    private final HttpServer server;
    private final ExecutorService executor;

    public ApiServer(Plugin plugin, LinkService links, String host, int port, String token) throws IOException {
        this.plugin = plugin;
        this.links = links;
        this.token = token;
        this.server = HttpServer.create(new InetSocketAddress(host, port), 0);
        this.executor = Executors.newFixedThreadPool(4, runnable -> {
            Thread thread = new Thread(runnable, "VetoCore-API");
            thread.setDaemon(true);
            return thread;
        });
        server.setExecutor(executor);
        server.createContext("/api/", this::handle);
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(1);
        executor.shutdownNow();
    }

    private void handle(HttpExchange exchange) {
        try {
            if (!Requests.bearerMatches(token, exchange.getRequestHeaders().getFirst("Authorization"))) {
                send(exchange, 401, error("unauthorized"));
                return;
            }
            String route = exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath();
            switch (route) {
                case "GET /api/health" -> send(exchange, 200, Map.of("ok", true));
                case "GET /api/players" -> players(exchange);
                case "GET /api/link" -> getLink(exchange);
                case "POST /api/link" -> confirmLink(exchange);
                case "DELETE /api/link" -> deleteLink(exchange);
                case "POST /api/chat" -> chat(exchange);
                default -> send(exchange, 404, error("not_found"));
            }
        } catch (BadRequest e) {
            send(exchange, 400, error(e.getMessage()));
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "API request failed", e);
            send(exchange, 500, error("internal_error"));
        } finally {
            exchange.close();
        }
    }

    private void players(HttpExchange exchange) throws Exception {
        // Bukkit's player list belongs to the main thread, so read it there.
        Map<String, Object> result = Bukkit.getScheduler().callSyncMethod(plugin, () -> {
            List<Map<String, String>> players = Bukkit.getOnlinePlayers().stream()
                    .map(p -> Map.of("name", p.getName(), "uuid", p.getUniqueId().toString()))
                    .toList();
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("online", players.size());
            body.put("max", Bukkit.getMaxPlayers());
            body.put("players", players);
            return body;
        }).get(3, TimeUnit.SECONDS);
        send(exchange, 200, result);
    }

    private void getLink(HttpExchange exchange) throws Exception {
        Map<String, String> query = Requests.query(exchange.getRequestURI().getRawQuery());
        Optional<LinkStore.Link> link;
        if (query.containsKey("discordId")) {
            link = links.findByDiscord(requireDiscordId(query.get("discordId")));
        } else if (query.containsKey("uuid")) {
            link = links.findByUuid(parseUuid(query.get("uuid")));
        } else {
            throw new BadRequest("discordId_or_uuid_required");
        }
        sendLink(exchange, link);
    }

    private void confirmLink(HttpExchange exchange) throws Exception {
        JsonObject body = readJson(exchange);
        String code = string(body, "code");
        String discordId = requireDiscordId(string(body, "discordId"));
        if (!Requests.isLinkCode(code)) {
            send(exchange, 404, error("invalid_code"));
            return;
        }
        LinkService.ConfirmResult result = links.confirm(code, discordId);
        switch (result.status()) {
            case LINKED -> send(exchange, 200, linkJson(result.link()));
            case INVALID_CODE -> send(exchange, 404, error("invalid_code"));
            case DISCORD_TAKEN -> send(exchange, 409, error("discord_taken"));
        }
    }

    private void deleteLink(HttpExchange exchange) throws Exception {
        Map<String, String> query = Requests.query(exchange.getRequestURI().getRawQuery());
        sendLink(exchange, links.unlinkDiscord(requireDiscordId(query.get("discordId"))));
    }

    private void chat(HttpExchange exchange) throws Exception {
        JsonObject body = readJson(exchange);
        String author = Requests.clean(string(body, "author"), 32);
        String message = Requests.clean(string(body, "message"), 256);
        if (author.isEmpty() || message.isEmpty()) {
            throw new BadRequest("author_and_message_required");
        }
        // Plain text components: Discord users can't inject colours, click events or formatting.
        Component line = Component.text()
                .append(Component.text("[Discord] ", NamedTextColor.BLUE))
                .append(Component.text(author, NamedTextColor.GRAY))
                .append(Component.text(": ", NamedTextColor.DARK_GRAY))
                .append(Component.text(message, NamedTextColor.WHITE))
                .build();
        Bukkit.getScheduler().runTask(plugin, () -> Bukkit.getServer().sendMessage(line));
        send(exchange, 204, null);
    }

    private void sendLink(HttpExchange exchange, Optional<LinkStore.Link> link) {
        if (link.isPresent()) {
            send(exchange, 200, linkJson(link.get()));
        } else {
            send(exchange, 404, error("not_linked"));
        }
    }

    private static Map<String, Object> linkJson(LinkStore.Link link) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("uuid", link.uuid().toString());
        json.put("name", link.name());
        json.put("discordId", link.discordId());
        json.put("linkedAt", link.linkedAt());
        return json;
    }

    private JsonObject readJson(HttpExchange exchange) throws IOException {
        try (InputStream in = exchange.getRequestBody()) {
            byte[] bytes = in.readNBytes(MAX_BODY_BYTES + 1);
            if (bytes.length > MAX_BODY_BYTES) {
                throw new BadRequest("body_too_large");
            }
            JsonObject json = gson.fromJson(new String(bytes, StandardCharsets.UTF_8), JsonObject.class);
            if (json == null) {
                throw new BadRequest("json_body_required");
            }
            return json;
        } catch (JsonParseException | IllegalStateException e) {
            throw new BadRequest("invalid_json");
        }
    }

    private static String string(JsonObject json, String key) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : null;
    }

    private static String requireDiscordId(String value) {
        if (!Requests.isDiscordId(value)) {
            throw new BadRequest("invalid_discordId");
        }
        return value;
    }

    private static UUID parseUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BadRequest("invalid_uuid");
        }
    }

    private static Map<String, String> error(String code) {
        return Map.of("error", code);
    }

    private void send(HttpExchange exchange, int status, Object body) {
        try {
            if (body == null) {
                exchange.sendResponseHeaders(status, -1);
                return;
            }
            byte[] bytes = gson.toJson(body).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        } catch (IOException e) {
            // The bot hung up or a response was already started. Nothing useful left to do.
            plugin.getLogger().fine("Could not send API response: " + e.getMessage());
        }
    }

    private static final class BadRequest extends RuntimeException {
        BadRequest(String code) {
            super(code);
        }
    }
}
