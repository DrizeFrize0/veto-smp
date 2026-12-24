package io.github.drizefrize0.vetocore.api;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.drizefrize0.vetocore.link.LinkService;
import io.github.drizefrize0.vetocore.link.LinkStore;
import io.github.drizefrize0.vetocore.founder.FounderStore;
import io.github.drizefrize0.vetocore.ranks.RankSync;
import io.github.drizefrize0.vetocore.punish.Punishments;
import io.github.drizefrize0.vetocore.share.ChatShare;
import io.github.drizefrize0.vetocore.share.ShareWords;
import io.github.drizefrize0.vetocore.stats.PlayerStats;
import io.github.drizefrize0.vetocore.stats.StatsService;
import io.github.drizefrize0.vetocore.town.Town;
import io.github.drizefrize0.vetocore.town.TownService;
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
import java.util.function.Supplier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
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
 * POST   /api/chat   {"author","message"} -> 204, shows "[Discord | Role] author » message" in game
 *        optional: role, color "#rrggbb", replyTo, discordId, files {"[image]": Discord file address}
 * GET    /api/stats?name=… | ?uuid=… | ?discordId=… -> {"name","uuid","founder","ranks":[…],"stats":{…}}, or 404
 * POST   /api/rank {uuid, group, add} -> runs "lp user … parent add|remove group" (groups in ranks.discord-sync-groups only)
 * GET    /api/top?stat=playtime&limit=10  -> {"stat","entries":[{"name","uuid","value"}]}
 * GET    /api/town[?pending=1]            -> mayor, election, recall, rules, rule ideas (Town.snapshot), 404 if the town is off
 * POST   /api/town   {"action","discordId",…} -> 200 {"ok":true,"message"} | 409 {"error":"rejected","message"} | 404 not_linked
 *        actions: run {slogan}, withdraw, sign {candidate}, vote {candidate}, rally {message}, veto {rule},
 *        recall-sign, recall-vote {yes}, suggest {name, description}, suggestion-vote {id}, tax {percent},
 *        moderate {id, approve, kind, staff}  (no discordId: the bot only sends this for staff)
 * POST   /api/punish {"action","player","duration","reason","staff"} -> 200 {"command"} | 400 error code
 * POST   /api/save   {"mode":"pause"|"resume"} -> 200 {"saving"}  (backup.sh: flush + pause saving, then resume)
 * POST   /api/setup  {"command":"vetosetup patch all confirm"} -> 200 {"ran"}  (hub setup only: SetupAllowlist)
 * </pre>
 */
public final class ApiServer {

    private static final int MAX_BODY_BYTES = 8 * 1024;

    private final Plugin plugin;
    private final LinkService links;
    private final TownService town;
    private final StatsService stats;
    private final FounderStore founders;
    private final RankSync rankSync;
    private final ChatShare share;
    private final Supplier<Map<String, String>> punishCommands;
    private final String token;
    private final Gson gson = new Gson();
    private final HttpServer server;
    private final ExecutorService executor;

    public ApiServer(Plugin plugin, LinkService links, TownService town, StatsService stats, FounderStore founders,
            RankSync rankSync, ChatShare share, Supplier<Map<String, String>> punishCommands, String host, int port, String token) throws IOException {
        this.plugin = plugin;
        this.links = links;
        this.town = town;
        this.stats = stats;
        this.founders = founders;
        this.rankSync = rankSync;
        this.share = share;
        this.punishCommands = punishCommands;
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
                case "GET /api/stats" -> playerStats(exchange);
                case "GET /api/top" -> top(exchange);
                case "GET /api/town" -> getTown(exchange);
                case "POST /api/town" -> townAction(exchange);
                case "POST /api/punish" -> punish(exchange);
                case "POST /api/rank" -> rank(exchange);
                case "POST /api/save" -> save(exchange);
                case "POST /api/setup" -> setup(exchange);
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
        String role = Requests.clean(string(body, "role"), 32);
        String replyTo = Requests.clean(string(body, "replyTo"), 32);
        TextColor color = TextColor.fromHexString(String.valueOf(string(body, "color")));
        Map<String, String> files = new LinkedHashMap<>();
        if (body.has("files") && body.get("files").isJsonObject()) {
            body.getAsJsonObject("files").entrySet().stream().limit(10)
                    .filter(e -> e.getValue().isJsonPrimitive() && DiscordText.isDiscordFile(e.getValue().getAsString()))
                    .forEach(e -> files.put(e.getKey(), e.getValue().getAsString()));
        }
        String discordId = string(body, "discordId");
        Optional<LinkStore.Link> link = Requests.isDiscordId(discordId) ? links.findByDiscord(discordId) : Optional.empty();

        // Text components, not colour codes: Discord users can't inject colours, commands or formatting.
        TextComponent.Builder hover = Component.text().append(Component.text(author + " on Discord", NamedTextColor.WHITE));
        link.ifPresent(l -> hover.append(Component.newline()).append(Component.text("Plays as " + l.name(), NamedTextColor.GRAY)));
        TextComponent.Builder line = Component.text()
                .append(Component.text(role.isEmpty() ? "[Discord] " : "[Discord | " + role + "] ", NamedTextColor.BLUE))
                .append(Component.text(author, color == null ? NamedTextColor.GRAY : color).hoverEvent(HoverEvent.showText(hover.build())));
        if (!replyTo.isEmpty()) {
            line.append(Component.text(" to " + replyTo, NamedTextColor.DARK_GRAY));
        }
        line.append(Component.text(" \u00bb ", NamedTextColor.DARK_GRAY));
        for (DiscordText.Part part : DiscordText.split(message, files)) {
            Component text = Component.text(part.text(), part.url() == null ? NamedTextColor.WHITE : NamedTextColor.AQUA);
            line.append(part.url() == null ? text : text.clickEvent(ClickEvent.openUrl(part.url()))
                    .hoverEvent(HoverEvent.showText(Component.text("Click to open", NamedTextColor.GRAY))));
        }
        Component built = line.build();
        Bukkit.getScheduler().runTask(plugin, () -> {
            Bukkit.getConsoleSender().sendMessage(built);
            for (Player player : Bukkit.getOnlinePlayers()) {
                boolean named = ShareWords.mention(player.getName()).matcher(message + " " + replyTo).find();
                player.sendMessage(named ? ChatShare.highlight(built, player) : built);
                if (named) {
                    share.ping(player);
                }
            }
        });
        send(exchange, 204, null);
    }

    private void playerStats(HttpExchange exchange) throws Exception {
        Map<String, String> query = Requests.query(exchange.getRequestURI().getRawQuery());
        UUID uuid;
        String name;
        if (query.containsKey("discordId")) {
            Optional<LinkStore.Link> link = links.findByDiscord(requireDiscordId(query.get("discordId")));
            if (link.isEmpty()) {
                send(exchange, 404, error("not_linked"));
                return;
            }
            uuid = link.get().uuid();
            name = link.get().name();
        } else if (query.containsKey("uuid")) {
            uuid = parseUuid(query.get("uuid"));
            name = Bukkit.getOfflinePlayer(uuid).getName();
        } else if (query.containsKey("name")) {
            OfflinePlayer player = Bukkit.getOfflinePlayerIfCached(Requests.clean(query.get("name"), 16));
            if (player == null) {
                send(exchange, 404, error("unknown_player"));
                return;
            }
            uuid = player.getUniqueId();
            name = player.getName();
        } else {
            throw new BadRequest("name_uuid_or_discordId_required");
        }
        if (name == null) {
            send(exchange, 404, error("unknown_player"));
            return;
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("uuid", uuid.toString());
        body.put("founder", founders.isFounder(uuid));
        body.put("ranks", List.copyOf(rankSync.given(uuid)));
        body.put("stats", stats.of(uuid).toJson());
        send(exchange, 200, body);
    }

    private void top(HttpExchange exchange) {
        Map<String, String> query = Requests.query(exchange.getRequestURI().getRawQuery());
        PlayerStats.Stat stat = PlayerStats.Stat.fromKey(query.getOrDefault("stat", "playtime"));
        if (stat == null) {
            throw new BadRequest("invalid_stat");
        }
        int limit;
        try {
            limit = Math.max(1, Math.min(25, Integer.parseInt(query.getOrDefault("limit", "10"))));
        } catch (NumberFormatException e) {
            throw new BadRequest("invalid_limit");
        }
        List<Map<String, Object>> entries = stats.top(stat, limit).stream()
                .map(e -> Map.<String, Object>of("name", e.name(), "uuid", e.uuid().toString(), "value", e.value()))
                .toList();
        send(exchange, 200, Map.of("stat", stat.key, "entries", entries));
    }

    private void getTown(HttpExchange exchange) {
        if (town == null) {
            send(exchange, 404, error("town_off"));
            return;
        }
        Map<String, String> query = Requests.query(exchange.getRequestURI().getRawQuery());
        send(exchange, 200, town.town().snapshot(java.time.Instant.now(), "1".equals(query.get("pending"))));
    }

    /** Discord buttons and commands for the town. Same rules and messages as in game. */
    private void townAction(HttpExchange exchange) throws Exception {
        if (town == null) {
            send(exchange, 404, error("town_off"));
            return;
        }
        JsonObject body = readJson(exchange);
        String action = string(body, "action");
        Town t = town.town();
        java.time.Instant now = java.time.Instant.now();
        if ("moderate".equals(action)) {
            int id = integer(body, "id");
            boolean approve = body.has("approve") && body.get("approve").getAsBoolean();
            reply(exchange, t.moderate(id, approve, string(body, "kind"), "", Requests.clean(String.valueOf(string(body, "staff")), 32)));
            return;
        }
        Optional<LinkStore.Link> link = links.findByDiscord(requireDiscordId(string(body, "discordId")));
        if (link.isEmpty()) {
            send(exchange, 404, error("not_linked"));
            return;
        }
        Town.Citizen me = town.citizen(link.get().uuid(), link.get().name());
        Town.Outcome outcome = switch (action == null ? "" : action) {
            case "run" -> t.run(me, string(body, "slogan"), now);
            case "withdraw" -> t.withdraw(me);
            case "sign" -> t.sign(me, string(body, "candidate"), now);
            case "vote" -> t.vote(me, string(body, "candidate"), now);
            case "rally" -> t.rally(me, string(body, "message"), now);
            case "veto" -> t.veto(me, String.valueOf(string(body, "rule")), now);
            case "recall-sign" -> t.recallSign(me, now);
            case "recall-vote" -> t.recallVote(me, body.has("yes") && body.get("yes").getAsBoolean(), now);
            case "suggest" -> t.suggest(me, string(body, "name"), string(body, "description"), now);
            case "suggestion-vote" -> t.suggestionVote(me, integer(body, "id"));
            case "tax" -> t.setTax(me, integer(body, "percent"));
            default -> throw new BadRequest("invalid_action");
        };
        reply(exchange, outcome);
    }

    private void reply(HttpExchange exchange, Town.Outcome outcome) {
        town.after(outcome);
        Map<String, Object> body = new LinkedHashMap<>();
        if (outcome.ok()) {
            body.put("ok", true);
        } else {
            body.put("error", "rejected");
        }
        body.put("message", outcome.message());
        send(exchange, outcome.ok() ? 200 : 409, body);
    }

    private static int integer(JsonObject json, String key) {
        try {
            return Integer.parseInt(String.valueOf(string(json, key)));
        } catch (NumberFormatException e) {
            throw new BadRequest("invalid_" + key);
        }
    }

    private void punish(HttpExchange exchange) throws Exception {
        JsonObject body = readJson(exchange);
        String command;
        try {
            command = Punishments.command(punishCommands.get(), Punishments.action(string(body, "action")),
                    string(body, "player"), string(body, "duration"), string(body, "reason"), string(body, "staff"));
        } catch (IllegalArgumentException e) {
            throw new BadRequest(e.getMessage());
        }
        plugin.getLogger().info("Discord punishment: " + command);
        boolean ran = Bukkit.getScheduler().callSyncMethod(plugin,
                () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)).get(5, TimeUnit.SECONDS);
        if (!ran) {
            send(exchange, 502, error("command_failed"));
            return;
        }
        send(exchange, 200, Map.of("command", command));
    }

    /** Discord staff role changed: mirror it to the LuckPerms group. */
    private void rank(HttpExchange exchange) throws Exception {
        JsonObject body = readJson(exchange);
        UUID uuid = parseUuid(string(body, "uuid"));
        boolean add = body.has("add") && body.get("add").getAsBoolean();
        String name = Bukkit.getOfflinePlayer(uuid).getName();
        String command = rankSync.command(name, string(body, "group"), add);
        if (command == null) {
            throw new BadRequest("group_not_allowed");
        }
        plugin.getLogger().info("Discord rank sync: " + command);
        boolean ran = Bukkit.getScheduler().callSyncMethod(plugin,
                () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)).get(5, TimeUnit.SECONDS);
        if (!ran) {
            send(exchange, 502, error("command_failed"));
            return;
        }
        send(exchange, 200, Map.of("command", command));
    }

    /** Hub setup from the server machine without RCON (pastes, /vetosetup hub, /showcase reload). */
    private void setup(HttpExchange exchange) throws Exception {
        String command = string(readJson(exchange), "command");
        if (!SetupAllowlist.allowed(command)) {
            throw new BadRequest("command_not_allowed");
        }
        String line = command.trim();
        boolean ran = Bukkit.getScheduler().callSyncMethod(plugin,
                () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), line)).get(30, TimeUnit.SECONDS);
        plugin.getLogger().info("API setup: " + line + (ran ? "" : " (failed)"));
        send(exchange, 200, Map.of("ran", ran, "command", line));
    }

    /** For backups: "pause" writes everything to disk and stops autosave, "resume" turns it back on. */
    private void save(HttpExchange exchange) throws Exception {
        String mode = string(readJson(exchange), "mode");
        List<String> commands = switch (mode == null ? "" : mode) {
            case "pause" -> List.of("save-all flush", "save-off");
            case "resume" -> List.of("save-on");
            default -> throw new BadRequest("invalid_mode");
        };
        // save-all flush runs on the main thread and returns once the worlds are on disk.
        Bukkit.getScheduler().callSyncMethod(plugin, () -> {
            commands.forEach(c -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c));
            return null;
        }).get(120, TimeUnit.SECONDS);
        plugin.getLogger().info("Backup: saving " + ("pause".equals(mode) ? "paused" : "resumed"));
        send(exchange, 200, Map.of("saving", !"pause".equals(mode)));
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
