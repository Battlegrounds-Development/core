package me.remag501.core.internal.update;

import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

/** Builds small plugin jars and serves them like GitHub release downloads. */
final class TestJars implements AutoCloseable {

    static byte[] pluginJar(String name, String version, String extraYml) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (JarOutputStream jar = new JarOutputStream(bytes)) {
                jar.putNextEntry(new JarEntry("plugin.yml"));
                jar.write(("name: " + name + "\nversion: '" + version + "'\nmain: x.Main\napi-version: '1.21'\n"
                        + extraYml).getBytes(StandardCharsets.UTF_8));
                jar.closeEntry();
            }
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static byte[] pluginJar(String name, String version) {
        return pluginJar(name, version, "");
    }

    static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static Path write(Path dir, String fileName, byte[] data) throws IOException {
        Files.createDirectories(dir);
        return Files.write(dir.resolve(fileName), data);
    }

    private final HttpServer server;
    private final Map<String, byte[]> files = new ConcurrentHashMap<>();

    TestJars() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            byte[] body = files.get(ex.getRequestURI().getPath());
            if (body == null) {
                ex.sendResponseHeaders(404, -1);
            } else {
                ex.sendResponseHeaders(200, body.length);
                try (OutputStream os = ex.getResponseBody()) {
                    os.write(body);
                }
            }
            ex.close();
        });
        server.start();
    }

    /** Where the fake org's downloads live; pass to {@link Downloader} as the allowed prefix. */
    String orgPrefix() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/" + BgsPluginRegistry.ORG + "/";
    }

    /** Publishes {@code data} as a release asset and returns the release, with its real size and sha256. */
    ReleaseInfo release(String repo, String version, String fileName, byte[] data) {
        return release(repo, version, fileName, data, sha256(data));
    }

    /** Same, but advertising {@code sha256} (to test a mismatch). */
    ReleaseInfo release(String repo, String version, String fileName, byte[] data, String sha256) {
        Version v = Version.parse(version).orElseThrow();
        String path = "/" + BgsPluginRegistry.ORG + "/" + repo + "/releases/download/" + v.tag() + "/" + fileName;
        files.put(path, data);
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + path;
        return new ReleaseInfo(v, v.tag(), Instant.EPOCH, "https://example/" + v.tag(),
                Optional.of(new ReleaseInfo.Asset(fileName, url, data.length, sha256)));
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
