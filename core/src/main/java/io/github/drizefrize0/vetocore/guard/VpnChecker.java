package io.github.drizefrize0.vetocore.guard;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.InetAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Asks proxycheck.io (v2 API) whether an IP is a VPN or proxy. Free: 100 checks a day without a key,
 * 1,000 with a free key. Results are cached for a day so the same player rejoining costs nothing.
 *
 * <p>If the API is down or the daily limit is used up, the player is let in (fail open): a broken
 * VPN check must never lock real players out.
 */
public final class VpnChecker {

    /** What the API said. {@code known} is false when we couldn't get an answer. */
    public record Verdict(boolean known, boolean vpn, String type) {
        static final Verdict UNKNOWN = new Verdict(false, false, "");
    }

    private record Cached(Verdict verdict, Instant until) {
    }

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();
    private final String key;
    private final Clock clock;

    public VpnChecker(String key, Clock clock) {
        this.key = key == null ? "" : key.trim();
        this.clock = clock;
    }

    /** Blocking HTTP call (max ~5 s). Only call from an async event like AsyncPlayerPreLoginEvent. */
    public Verdict check(String ip) {
        Instant now = clock.instant();
        Cached cached = cache.get(ip);
        if (cached != null && now.isBefore(cached.until())) {
            return cached.verdict();
        }
        Verdict verdict;
        try {
            String url = "https://proxycheck.io/v2/" + URLEncoder.encode(ip, StandardCharsets.UTF_8) + "?vpn=1"
                    + (key.isEmpty() ? "" : "&key=" + URLEncoder.encode(key, StandardCharsets.UTF_8));
            HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(5)).GET().build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            verdict = response.statusCode() == 200 ? parse(response.body(), ip) : Verdict.UNKNOWN;
        } catch (Exception e) {
            verdict = Verdict.UNKNOWN;
        }
        if (verdict.known()) {
            cache.put(ip, new Cached(verdict, now.plus(Duration.ofHours(24))));
            if (cache.size() > 5000) {
                cache.entrySet().removeIf(entry -> !now.isBefore(entry.getValue().until()));
            }
        }
        return verdict;
    }

    /** Reads a proxycheck v2 answer like {"status":"ok","1.2.3.4":{"proxy":"yes","type":"VPN"}}. */
    static Verdict parse(String body, String ip) {
        try {
            JsonObject root = JsonParser.parseString(body).getAsJsonObject();
            String status = root.has("status") ? root.get("status").getAsString() : "";
            // "warning" still carries a result (e.g. close to the daily limit); "denied"/"error" don't.
            if (!status.equals("ok") && !status.equals("warning")) {
                return Verdict.UNKNOWN;
            }
            JsonElement entry = root.get(ip);
            if (entry == null || !entry.isJsonObject()) {
                return Verdict.UNKNOWN;
            }
            JsonObject result = entry.getAsJsonObject();
            boolean proxy = result.has("proxy") && "yes".equalsIgnoreCase(result.get("proxy").getAsString());
            String type = result.has("type") ? result.get("type").getAsString() : "";
            return new Verdict(true, proxy, type);
        } catch (RuntimeException e) {
            return Verdict.UNKNOWN;
        }
    }

    /** Home network, localhost and Tailscale IPs are never checked (and the API can't judge them anyway). */
    public static boolean isPrivate(InetAddress address) {
        if (address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()
                || address.isAnyLocalAddress()) {
            return true;
        }
        byte[] b = address.getAddress();
        // 100.64.0.0/10: carrier-grade NAT, which Tailscale uses.
        return b.length == 4 && (b[0] & 0xff) == 100 && (b[1] & 0xc0) == 64;
    }
}
