package me.remag501.core.internal.update;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * Downloads a release jar and proves it is the file GitHub published.
 *
 * <ul>
 *   <li>Only URLs under {@code allowedPrefix} (the org's release downloads) are fetched.</li>
 *   <li>GitHub redirects to its file CDN; an HTTPS download is never allowed to drop to HTTP.</li>
 *   <li>The size and SHA-256 must match what the GitHub API reported, or the file is rejected.</li>
 * </ul>
 * The caller owns {@code dest} and deletes it on failure.
 */
public final class Downloader {

    /** Release downloads in the org; GitHub then redirects to its CDN. */
    public static final String RELEASE_PREFIX = "https://github.com/" + BgsPluginRegistry.ORG + "/";
    /** No BGS jar is anywhere near this; anything bigger is not what we asked for. */
    static final long MAX_BYTES = 64L * 1024 * 1024;
    private static final Pattern SHA256 = Pattern.compile("^[0-9a-fA-F]{64}$");

    private final HttpClient http;
    private final String allowedPrefix;
    private final String userAgent;

    public Downloader(String allowedPrefix, String userAgent) {
        this.allowedPrefix = allowedPrefix;
        this.userAgent = userAgent;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL) // NORMAL never follows HTTPS -> HTTP
                .build();
    }

    void download(String url, long expectedSize, String sha256, Path dest) throws IOException {
        if (url == null || !url.startsWith(allowedPrefix) || url.contains("..")) {
            throw new IOException("refusing to download from outside " + allowedPrefix + ": " + url);
        }
        if (sha256 == null || !SHA256.matcher(sha256).matches()) {
            throw new IOException("GitHub reports no checksum for this file, so it can't be verified");
        }
        if (expectedSize > MAX_BYTES) {
            throw new IOException("file is too large (" + expectedSize + " bytes)");
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMinutes(2))
                .header("User-Agent", userAgent)
                .GET()
                .build();
        HttpResponse<InputStream> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("download interrupted", e);
        }
        try (InputStream in = response.body()) {
            if (response.statusCode() != 200) {
                throw new IOException("download failed: HTTP " + response.statusCode());
            }
            if (allowedPrefix.startsWith("https://") && !"https".equalsIgnoreCase(response.uri().getScheme())) {
                throw new IOException("download was redirected off HTTPS: " + response.uri());
            }
            String actual = copyAndHash(in, dest);
            long size = Files.size(dest);
            if (expectedSize > 0 && size != expectedSize) {
                throw new IOException("download incomplete: got " + size + " of " + expectedSize + " bytes");
            }
            if (!actual.equalsIgnoreCase(sha256)) {
                throw new IOException("checksum mismatch: expected " + sha256 + ", got " + actual);
            }
        }
    }

    private static String copyAndHash(InputStream in, Path dest) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 unavailable", e);
        }
        long total = 0;
        byte[] buf = new byte[64 * 1024];
        try (OutputStream out = Files.newOutputStream(dest)) {
            int n;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > MAX_BYTES) {
                    throw new IOException("download is larger than " + MAX_BYTES + " bytes");
                }
                digest.update(buf, 0, n);
                out.write(buf, 0, n);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
