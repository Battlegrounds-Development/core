package me.remag501.core.internal.update;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GitHubClientTest {

    static final String RELEASES = """
            [
              {"tag_name":"v1.3.0","draft":false,"prerelease":false,"published_at":"2026-12-19T09:13:00Z",
               "html_url":"https://github.com/Battlegrounds-Development/armor/releases/tag/v1.3.0",
               "assets":[{"name":"BGSArmor-1.3.0.jar","size":158812,
                 "digest":"sha256:a44a8df89821d4f7fac5a2ea9dea0e327d15dadfb644fc66cb9fb229ff60c6ed",
                 "browser_download_url":"https://github.com/Battlegrounds-Development/armor/releases/download/v1.3.0/BGSArmor-1.3.0.jar"}]},
              {"tag_name":"v1.4.0-rc.1","draft":false,"prerelease":true,"published_at":"2026-12-20T09:13:00Z",
               "html_url":"https://example/rc","assets":[{"name":"BGSArmor-1.4.0-rc.1.jar","size":1,"digest":null,
                 "browser_download_url":"https://example/rc.jar"}]},
              {"tag_name":"v1.5.0","draft":true,"published_at":null,"html_url":"x","assets":[]},
              {"tag_name":"archive/v2.0.0","draft":false,"published_at":"2026-01-01T00:00:00Z","html_url":"x","assets":[]},
              {"tag_name":"v1.2.0","draft":false,"published_at":"2026-11-01T00:00:00Z","html_url":"x",
               "assets":[{"name":"BGSArmor-1.2.0-sources.jar","size":1,"browser_download_url":"x"}]}
            ]""";

    private HttpServer server;
    private final AtomicInteger hits = new AtomicInteger();
    private final AtomicReference<String> lastIfNoneMatch = new AtomicReference<>();
    private final AtomicReference<Integer> mode = new AtomicReference<>(200);

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/repos/Battlegrounds-Development/", ex -> {
            hits.incrementAndGet();
            lastIfNoneMatch.set(ex.getRequestHeaders().getFirst("If-None-Match"));
            int status = mode.get();
            if (status == 200 && "\"etag-1\"".equals(lastIfNoneMatch.get())) {
                status = 304;
            }
            byte[] body = status == 200 ? RELEASES.getBytes(StandardCharsets.UTF_8) : new byte[0];
            ex.getResponseHeaders().add("ETag", "\"etag-1\"");
            if (status == 403) {
                ex.getResponseHeaders().add("X-RateLimit-Remaining", "0");
                ex.getResponseHeaders().add("X-RateLimit-Reset",
                        String.valueOf(Instant.now().plusSeconds(600).getEpochSecond()));
            }
            ex.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            if (body.length > 0) {
                try (OutputStream os = ex.getResponseBody()) {
                    os.write(body);
                }
            }
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private GitHubClient client(Path cache) {
        return new GitHubClient("http://127.0.0.1:" + server.getAddress().getPort(), "test", cache);
    }

    @Test
    void parsesReleasesNewestFirstSkippingDraftsAndArchiveTags() throws Exception {
        List<ReleaseInfo> releases = client(null).releases("armor");
        assertEquals(List.of("1.4.0-rc.1", "1.3.0", "1.2.0"),
                releases.stream().map(r -> r.version().toString()).toList());
        ReleaseInfo.Asset jar = releases.get(1).jar().orElseThrow();
        assertEquals("BGSArmor-1.3.0.jar", jar.name());
        assertEquals("a44a8df89821d4f7fac5a2ea9dea0e327d15dadfb644fc66cb9fb229ff60c6ed", jar.sha256());
        assertEquals("", releases.get(0).jar().orElseThrow().sha256(), "null digest -> empty");
        assertTrue(releases.get(2).jar().isEmpty(), "sources jars are not the plugin jar");
    }

    @Test
    void reusesEtagAcrossRestarts(@TempDir Path dir) throws Exception {
        Path cache = dir.resolve("updater-cache.json");
        client(cache).releases("armor");
        // A fresh client (as after a restart) sends the stored ETag and accepts a 304.
        List<ReleaseInfo> again = client(cache).releases("armor");
        assertEquals("\"etag-1\"", lastIfNoneMatch.get());
        assertEquals(3, again.size());
    }

    @Test
    void rateLimitFallsBackToCacheThenStopsAsking(@TempDir Path dir) throws Exception {
        GitHubClient c = client(dir.resolve("cache.json"));
        c.releases("armor");
        mode.set(403);
        lastIfNoneMatch.set(null);
        // Cache present: rate limit is answered from cache.
        assertEquals(3, c.releases("armor").size());
        int before = hits.get();
        // Until the reset time, GitHub isn't asked again at all.
        c.releases("armor");
        assertEquals(before, hits.get());
        // A repo with nothing cached reports the rate limit in words.
        GitHubClient.LookupException e = assertThrows(GitHubClient.LookupException.class, () -> c.releases("perks"));
        assertTrue(e.rateLimited());
        assertTrue(e.getMessage().contains("rate limit"));
    }

    @Test
    void reportsMissingRepoAndUnreachableGitHub() {
        mode.set(404);
        GitHubClient.LookupException missing = assertThrows(GitHubClient.LookupException.class,
                () -> client(null).releases("nope"));
        assertTrue(missing.getMessage().contains("not found"));

        GitHubClient offline = new GitHubClient("http://127.0.0.1:1", "test", null);
        GitHubClient.LookupException down = assertThrows(GitHubClient.LookupException.class,
                () -> offline.releases("armor"));
        assertTrue(down.getMessage().startsWith("can't reach GitHub"));
    }

    @Test
    void refusesUnsafeRepoNames() {
        assertThrows(GitHubClient.LookupException.class, () -> client(null).releases("../users"));
        assertEquals(0, hits.get());
    }
}
