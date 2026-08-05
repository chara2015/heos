package heos.integrations;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import heos.utils.HeosLogger;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Small, synchronous adapter around Mojang's profile endpoint. */
public final class MojangApi {
    private static final URI PROFILE_ENDPOINT = URI.create("https://api.mojang.com/users/profiles/minecraft/");
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final long PRESENT_TTL = Duration.ofHours(6).toMillis();
    private static final long ABSENT_TTL = Duration.ofMinutes(5).toMillis();
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NEVER).build();
    private static final Map<String, CacheEntry> ENTRIES = new ConcurrentHashMap<>();

    private MojangApi() { }

    public enum LookupResultType { FOUND, NOT_FOUND, ERROR }

    public static class LookupResult {
        public final LookupResultType type;
        public final UUID uuid;
        public LookupResult(LookupResultType type, UUID uuid) { this.type = type; this.uuid = uuid; }
    }

    public static LookupResult lookupAccount(String username) {
        if (!isValidMojangUsername(username)) return new LookupResult(LookupResultType.NOT_FOUND, null);
        String key = username.toLowerCase(Locale.ROOT);
        CacheEntry known = ENTRIES.get(key);
        if (known != null && known.isUsable()) return known.value;
        try {
            HttpRequest request = HttpRequest.newBuilder(PROFILE_ENDPOINT.resolve(username)).GET().timeout(TIMEOUT).build();
            HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) return remember(key, decodeProfile(username, response.body()), PRESENT_TTL);
            if (response.statusCode() == 204 || response.statusCode() == 404) return remember(key, new LookupResult(LookupResultType.NOT_FOUND, null), ABSENT_TTL);
            HeosLogger.warn("Mojang profile lookup returned HTTP " + response.statusCode() + " for " + username);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            HeosLogger.warn("Mojang profile lookup interrupted for " + username);
        } catch (IOException | RuntimeException exception) {
            HeosLogger.error("Mojang profile lookup failed for " + username, exception);
        }
        return known == null ? new LookupResult(LookupResultType.ERROR, null) : known.value;
    }

    private static LookupResult decodeProfile(String username, String body) {
        JsonObject profile = JsonParser.parseString(body).getAsJsonObject();
        String rawId = profile.has("id") ? profile.get("id").getAsString() : "";
        if (!rawId.matches("[0-9A-Fa-f]{32}")) {
            HeosLogger.warn("Mojang returned an unusable profile id for " + username);
            return new LookupResult(LookupResultType.ERROR, null);
        }
        String uuid = rawId.substring(0, 8) + "-" + rawId.substring(8, 12) + "-" + rawId.substring(12, 16) + "-" + rawId.substring(16, 20) + "-" + rawId.substring(20);
        return new LookupResult(LookupResultType.FOUND, UUID.fromString(uuid));
    }

    private static LookupResult remember(String key, LookupResult result, long lifetime) {
        ENTRIES.put(key, new CacheEntry(result, System.currentTimeMillis() + lifetime));
        return result;
    }

    public static boolean isValidMojangUsername(String username) {
        return username != null && username.matches("[A-Za-z0-9_]{3,16}");
    }

    public static boolean isAllowedOfflineUsername(String username) { return isAllowedOfflineUsername(username, false, false); }
    public static boolean isAllowedOfflineUsername(String username, boolean extraCharacters) { return isAllowedOfflineUsername(username, extraCharacters, false); }

    public static boolean isAllowedOfflineUsername(String username, boolean extraCharacters, boolean unicode) {
        if (username == null || username.codePointCount(0, username.length()) < 3 || username.codePointCount(0, username.length()) > 16) return false;
        return unicode ? username.codePoints().allMatch(point -> Character.isLetterOrDigit(point) || Character.getType(point) == Character.NON_SPACING_MARK || point == '_' || (extraCharacters && (point == '+' || point == '-' || point == '.')))
                : username.matches(extraCharacters ? "[A-Za-z0-9_+\\-.]{3,16}" : "[A-Za-z0-9_]{3,16}");
    }

    private record CacheEntry(LookupResult value, long expiresAt) {
        boolean isUsable() { return System.currentTimeMillis() < expiresAt; }
    }
}
