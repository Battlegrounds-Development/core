package me.remag501.core.internal.update;

import java.util.Comparator;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A BGS plugin version, as produced by the build-logic conventions.
 *
 * <ul>
 *   <li>{@code 1.3.0}: a release (tag {@code v1.3.0})</li>
 *   <li>{@code 1.4.0-rc.1}: a release candidate (tag {@code v1.4.0-rc.1})</li>
 *   <li>{@code 1.3.0-6-g459d690-SNAPSHOT}: a dev build, 6 commits after {@code v1.3.0}</li>
 *   <li>{@code 1.3.0-dirty-SNAPSHOT}, {@code 0.0.0-g1eac117-SNAPSHOT}: local builds</li>
 * </ul>
 *
 * Ordering: {@code 1.4.0-rc.1 < 1.4.0-rc.1-2-gabc-SNAPSHOT < 1.4.0 < 1.4.0-3-gdef-SNAPSHOT < 1.4.1}.
 */
public final class Version implements Comparable<Version> {

    private static final Pattern FORMAT = Pattern.compile(
            "^v?(\\d+)\\.(\\d+)\\.(\\d+)"
                    + "(?:-rc\\.?(\\d+))?"          // release candidate
                    + "(?:-(\\d+))?"                // commits since the tag (git describe)
                    + "(?:-g([0-9a-f]{4,40}))?"     // commit (git describe)
                    + "(-dirty)?"
                    + "(-SNAPSHOT)?$",
            Pattern.CASE_INSENSITIVE);

    private static final Comparator<Version> ORDER = Comparator
            .comparingInt((Version v) -> v.major)
            .thenComparingInt(v -> v.minor)
            .thenComparingInt(v -> v.patch)
            // A final release sorts after all of its release candidates.
            .thenComparingInt(v -> v.rc < 0 ? Integer.MAX_VALUE : v.rc)
            // Dev builds sort after the tag they were built on.
            .thenComparingInt(v -> v.commitsAhead)
            .thenComparing(v -> v.devBuild);

    private final String raw;
    private final int major;
    private final int minor;
    private final int patch;
    private final int rc;
    private final int commitsAhead;
    private final boolean devBuild;

    private Version(String raw, int major, int minor, int patch, int rc, int commitsAhead, boolean devBuild) {
        this.raw = raw;
        this.major = major;
        this.minor = minor;
        this.patch = patch;
        this.rc = rc;
        this.commitsAhead = commitsAhead;
        this.devBuild = devBuild;
    }

    /** Parses a version or a {@code v}-prefixed tag; empty if it isn't a BGS version. */
    public static Optional<Version> parse(String text) {
        if (text == null) {
            return Optional.empty();
        }
        String raw = text.trim();
        Matcher m = FORMAT.matcher(raw);
        if (!m.matches()) {
            return Optional.empty();
        }
        if (raw.toLowerCase(Locale.ROOT).startsWith("v")) {
            raw = raw.substring(1);
        }
        return Optional.of(new Version(
                raw,
                Integer.parseInt(m.group(1)),
                Integer.parseInt(m.group(2)),
                Integer.parseInt(m.group(3)),
                m.group(4) == null ? -1 : Integer.parseInt(m.group(4)),
                m.group(5) == null ? 0 : Integer.parseInt(m.group(5)),
                m.group(5) != null || m.group(6) != null || m.group(7) != null || m.group(8) != null));
    }

    public int major() {
        return major;
    }

    /** True for release candidates (and dev builds made on top of one). */
    public boolean isReleaseCandidate() {
        return rc >= 0;
    }

    /** True for anything that isn't exactly a tagged release or RC. */
    public boolean isDevBuild() {
        return devBuild;
    }

    /** True for a plain {@code X.Y.Z} release. */
    public boolean isFinalRelease() {
        return !isReleaseCandidate() && !isDevBuild();
    }

    /** The git tag this version is released under, e.g. {@code v1.3.0}. */
    public String tag() {
        return "v" + raw;
    }

    @Override
    public int compareTo(Version other) {
        return ORDER.compare(this, other);
    }

    public boolean isNewerThan(Version other) {
        return compareTo(other) > 0;
    }

    /** Equal when they sort the same: {@code 1.3.0} equals {@code v1.3.0}. Builds differing only by commit are equal. */
    @Override
    public boolean equals(Object o) {
        return o instanceof Version v && compareTo(v) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(major, minor, patch, rc, commitsAhead, devBuild);
    }

    @Override
    public String toString() {
        return raw;
    }
}
