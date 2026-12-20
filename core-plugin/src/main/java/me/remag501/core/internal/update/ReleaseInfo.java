package me.remag501.core.internal.update;

import java.time.Instant;
import java.util.Optional;

/**
 * One GitHub release of a BGS plugin.
 *
 * @param version   parsed from the tag
 * @param tag       e.g. {@code v1.3.0}
 * @param published when the release was published
 * @param pageUrl   the release page on GitHub
 * @param jar       the plugin jar attached to the release, if any
 */
public record ReleaseInfo(Version version, String tag, Instant published, String pageUrl, Optional<Asset> jar) {

    /**
     * A downloadable release file.
     *
     * @param sha256 hex digest GitHub reports for the file (empty if GitHub didn't report one)
     */
    public record Asset(String name, String downloadUrl, long size, String sha256) {
    }
}
