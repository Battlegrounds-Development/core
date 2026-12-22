package me.remag501.core.internal.update;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Reads releases of Battlegrounds-Development repos from the GitHub REST API.
 *
 * <p>No login: release data is public. GitHub allows 60 unauthenticated requests per hour per IP;
 * each answer is kept with its ETag and re-checked with {@code If-None-Match}, and an unchanged
 * answer (304) doesn't count against that limit.
 */
public class GitHubClient {

    /** Why a lookup failed, in words an admin can act on. */
    public static final class LookupException extends Exception {
        public LookupException(String message) {
            super(message);
        }
    }

    /** GitHub's REST API. */
    public static final String API = "https://api.github.com";

    private static final Pattern JAR = Pattern.compile("(?i)^.+\\.jar$");
    private static final Pattern SOURCES = Pattern.compile("(?i)-(sources|javadoc)\\.jar$");

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final String apiBase;
    private final String userAgent;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    private record Cached(String etag, String body) {
    }

    /** @param apiBase {@code https://api.github.com} (tests pass a local server) */
    public GitHubClient(String apiBase, String userAgent) {
        this.apiBase = apiBase;
        this.userAgent = userAgent;
    }

    /** Releases of {@code repo}, newest version first. Drafts and tags that aren't BGS versions are skipped. */
    public List<ReleaseInfo> releases(String repo) throws LookupException {
        return parseReleases(get("/repos/" + BgsPluginRegistry.ORG + "/" + repo + "/releases?per_page=50"));
    }

    private String get(String path) throws LookupException {
        Cached cached = cache.get(path);
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(apiBase + path))
                .timeout(Duration.ofSeconds(15))
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", userAgent);
        if (cached != null && cached.etag() != null) {
            req.header("If-None-Match", cached.etag());
        }
        HttpResponse<String> res;
        try {
            res = http.send(req.GET().build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new LookupException("can't reach GitHub (" + e.getClass().getSimpleName() + ")");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LookupException("interrupted");
        }
        return switch (res.statusCode()) {
            case 200 -> {
                cache.put(path, new Cached(res.headers().firstValue("ETag").orElse(null), res.body()));
                yield res.body();
            }
            case 304 -> {
                if (cached == null) {
                    throw new LookupException("GitHub answered 304 without a cached copy");
                }
                yield cached.body();
            }
            case 403, 429 -> throw new LookupException("GitHub rate limit reached; try again within the hour");
            case 404 -> throw new LookupException("repo not found on GitHub");
            default -> throw new LookupException("GitHub answered HTTP " + res.statusCode());
        };
    }

    /** Any response that isn't the shape GitHub documents fails this one plugin's check, not the whole check. */
    static List<ReleaseInfo> parseReleases(String body) throws LookupException {
        try {
            List<ReleaseInfo> out = new ArrayList<>();
            for (JsonElement el : JsonParser.parseString(body).getAsJsonArray()) {
                JsonObject r = el.getAsJsonObject();
                Optional<Version> version = Version.parse(str(r, "tag_name"));
                if (r.get("draft").getAsBoolean() || version.isEmpty()) {
                    continue; // drafts, archive/* and other non-release tags
                }
                out.add(new ReleaseInfo(version.get(), str(r, "tag_name"), Instant.parse(str(r, "published_at")),
                        str(r, "html_url"), pluginJar(r)));
            }
            out.sort(Comparator.comparing(ReleaseInfo::version).reversed());
            return out;
        } catch (RuntimeException e) {
            throw new LookupException("unexpected GitHub response");
        }
    }

    private static Optional<ReleaseInfo.Asset> pluginJar(JsonObject release) {
        for (JsonElement el : release.getAsJsonArray("assets")) {
            JsonObject a = el.getAsJsonObject();
            String name = str(a, "name");
            if (JAR.matcher(name).matches() && !SOURCES.matcher(name).find()) {
                String digest = str(a, "digest");
                String sha = digest.startsWith("sha256:") ? digest.substring(7) : "";
                return Optional.of(new ReleaseInfo.Asset(name, str(a, "browser_download_url"),
                        a.get("size").getAsLong(), sha));
            }
        }
        return Optional.empty();
    }

    /** A string field, or "" when GitHub sends null (e.g. a missing digest). */
    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }
}
