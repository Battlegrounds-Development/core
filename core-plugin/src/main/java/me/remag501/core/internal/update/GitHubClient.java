package me.remag501.core.internal.update;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Reads releases of Battlegrounds-Development repos from the GitHub REST API.
 *
 * <p>No login: release data is public. GitHub allows 60 unauthenticated requests per hour per IP,
 * so responses are cached with their ETag and re-checked with {@code If-None-Match}; an unchanged
 * answer (304) costs nothing against the limit. The cache survives restarts.
 */
public class GitHubClient {

    /** Why a lookup failed, in words an admin can act on. */
    public static final class LookupException extends Exception {
        private final boolean rateLimited;

        public LookupException(String message, boolean rateLimited) {
            super(message);
            this.rateLimited = rateLimited;
        }

        public boolean rateLimited() {
            return rateLimited;
        }
    }

    /** GitHub's REST API. */
    public static final String API = "https://api.github.com";

    private static final Pattern REPO_NAME = Pattern.compile("^[A-Za-z0-9_.-]{1,100}$");
    private static final Pattern JAR = Pattern.compile("(?i)^.+\\.jar$");
    private static final Pattern SOURCES = Pattern.compile("(?i)-(sources|javadoc)\\.jar$");
    private static final Gson GSON = new Gson();

    private final HttpClient http;
    private final String apiBase;
    private final String userAgent;
    private final Path cacheFile;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private volatile Instant rateLimitedUntil = Instant.EPOCH;

    private record CacheEntry(String etag, String body) {
    }

    /**
     * @param apiBase   {@code https://api.github.com} (tests pass a local server)
     * @param cacheFile where ETags and bodies are kept between restarts; may be null
     */
    public GitHubClient(String apiBase, String userAgent, Path cacheFile) {
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        String base = apiBase;
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        this.apiBase = base;
        this.userAgent = userAgent;
        this.cacheFile = cacheFile;
        loadCache();
    }

    /** Releases of {@code repo}, newest version first. Drafts and tags that aren't BGS versions are skipped. */
    public List<ReleaseInfo> releases(String repo) throws LookupException {
        if (!REPO_NAME.matcher(repo).matches()) {
            throw new LookupException("invalid repo name '" + repo + "'", false);
        }
        String path = "/repos/" + BgsPluginRegistry.ORG + "/" + repo + "/releases?per_page=50";
        return parseReleases(get(path));
    }

    private String get(String path) throws LookupException {
        CacheEntry cached = cache.get(path);
        if (Instant.now().isBefore(rateLimitedUntil)) {
            if (cached != null) {
                return cached.body();
            }
            throw new LookupException("GitHub rate limit reached; retry after "
                    + rateLimitedUntil.toString().substring(11, 16) + " UTC", true);
        }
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
            if (cached != null) {
                return cached.body(); // offline: last known answer beats none
            }
            throw new LookupException("can't reach GitHub (" + e.getClass().getSimpleName() + ")", false);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LookupException("interrupted", false);
        }
        int status = res.statusCode();
        if (status == 304 && cached != null) {
            return cached.body();
        }
        if (status == 200) {
            String etag = res.headers().firstValue("ETag").orElse(null);
            cache.put(path, new CacheEntry(etag, res.body()));
            saveCache();
            return res.body();
        }
        if (status == 403 || status == 429) {
            String remaining = res.headers().firstValue("X-RateLimit-Remaining").orElse("");
            if ("0".equals(remaining) || status == 429) {
                long reset = res.headers().firstValue("X-RateLimit-Reset").map(Long::parseLong)
                        .orElse(Instant.now().plusSeconds(3600).getEpochSecond());
                rateLimitedUntil = Instant.ofEpochSecond(reset);
                if (cached != null) {
                    return cached.body();
                }
                throw new LookupException("GitHub rate limit reached; retry after "
                        + rateLimitedUntil.toString().substring(11, 16) + " UTC", true);
            }
        }
        if (status == 404) {
            throw new LookupException("repo not found on GitHub", false);
        }
        throw new LookupException("GitHub answered HTTP " + status, false);
    }

    static List<ReleaseInfo> parseReleases(String body) throws LookupException {
        JsonElement root;
        try {
            root = JsonParser.parseString(body);
        } catch (RuntimeException e) {
            throw new LookupException("GitHub sent something that isn't JSON", false);
        }
        if (!root.isJsonArray()) {
            throw new LookupException("unexpected GitHub response", false);
        }
        List<ReleaseInfo> out = new ArrayList<>();
        for (JsonElement el : root.getAsJsonArray()) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject r = el.getAsJsonObject();
            if (bool(r, "draft")) {
                continue;
            }
            String tag = str(r, "tag_name");
            Optional<Version> version = Version.parse(tag);
            if (version.isEmpty() || !tag.toLowerCase(Locale.ROOT).startsWith("v")) {
                continue; // archive/* and other non-release tags
            }
            Instant published;
            try {
                published = Instant.parse(str(r, "published_at"));
            } catch (RuntimeException e) {
                published = Instant.EPOCH;
            }
            out.add(new ReleaseInfo(version.get(), tag, published, str(r, "html_url"), pluginJar(r)));
        }
        out.sort(Comparator.comparing(ReleaseInfo::version).reversed());
        return out;
    }

    private static Optional<ReleaseInfo.Asset> pluginJar(JsonObject release) {
        JsonElement assets = release.get("assets");
        if (assets == null || !assets.isJsonArray()) {
            return Optional.empty();
        }
        JsonArray arr = assets.getAsJsonArray();
        for (JsonElement el : arr) {
            JsonObject a = el.getAsJsonObject();
            String name = str(a, "name");
            if (JAR.matcher(name).matches() && !SOURCES.matcher(name).find()) {
                String digest = str(a, "digest");
                String sha = digest.startsWith("sha256:") ? digest.substring(7) : "";
                long size = a.has("size") && !a.get("size").isJsonNull() ? a.get("size").getAsLong() : 0L;
                return Optional.of(new ReleaseInfo.Asset(name, str(a, "browser_download_url"), size, sha));
            }
        }
        return Optional.empty();
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }

    private static boolean bool(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && !e.isJsonNull() && e.getAsBoolean();
    }

    private void loadCache() {
        if (cacheFile == null || !Files.isRegularFile(cacheFile)) {
            return;
        }
        try {
            Map<String, CacheEntry> loaded = GSON.fromJson(Files.readString(cacheFile),
                    new TypeToken<HashMap<String, CacheEntry>>() { }.getType());
            if (loaded != null) {
                cache.putAll(loaded);
            }
        } catch (IOException | RuntimeException ignored) {
            // A broken cache only costs one extra request per repo.
        }
    }

    private synchronized void saveCache() {
        if (cacheFile == null) {
            return;
        }
        try {
            Files.createDirectories(cacheFile.getParent());
            Path tmp = cacheFile.resolveSibling(cacheFile.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(new HashMap<>(cache)));
            Files.move(tmp, cacheFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ignored) {
            // Caching is an optimisation only.
        }
    }
}
