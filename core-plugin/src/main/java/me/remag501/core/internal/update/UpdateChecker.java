package me.remag501.core.internal.update;

import me.remag501.core.internal.update.BgsPluginRegistry.BgsPlugin;
import me.remag501.core.internal.update.UpdaterConfig.Channel;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Compares installed BGS plugins with their GitHub releases. Pure logic: no Bukkit, no threads. */
public final class UpdateChecker {

    /** Fetches a repo's releases, newest first. */
    @FunctionalInterface
    public interface ReleaseLookup {
        List<ReleaseInfo> releases(String repo) throws GitHubClient.LookupException;
    }

    public enum State {
        /** Installed is the newest release on its channel. */
        UP_TO_DATE,
        /** A newer release exists on the plugin's channel. */
        UPDATE_AVAILABLE,
        /** Installed is newer than anything released (a dev build or an RC on the release channel). */
        AHEAD,
        /** Held on a pinned version; {@link PluginStatus#pinMatches()} says whether it's installed. */
        PINNED,
        /** The repo has no release this server can use (none yet, or none on BGSCore's major). */
        NO_RELEASES,
        /** The installed version string isn't a BGS version, so it can't be compared. */
        UNKNOWN_VERSION,
        /** GitHub couldn't be asked; see {@link PluginStatus#error()}. */
        ERROR
    }

    /**
     * Result for one plugin.
     *
     * @param target    the release this plugin should move to (newest on its channel, or the pin), if any
     * @param releases  every usable release on BGSCore's major, newest first (for {@code /bgs versions})
     */
    public record PluginStatus(BgsPlugin plugin, Channel channel, State state, Optional<ReleaseInfo> target,
                               String pin, boolean pinMatches, List<ReleaseInfo> releases, String error) {

        public boolean actionable() {
            return state == State.UPDATE_AVAILABLE || (state == State.PINNED && !pinMatches && target.isPresent());
        }
    }

    /** One full check of every plugin. */
    public record Report(Instant checkedAt, List<PluginStatus> plugins) {

        public List<PluginStatus> actionable() {
            return plugins.stream().filter(PluginStatus::actionable).toList();
        }

        public long errors() {
            return plugins.stream().filter(p -> p.state() == State.ERROR).count();
        }

        /** The status of the plugin {@code query} names (name, short name or repo), if it was checked. */
        public Optional<PluginStatus> find(String query) {
            return BgsPluginRegistry.find(plugins.stream().map(PluginStatus::plugin).toList(), query)
                    .flatMap(p -> plugins.stream().filter(s -> s.plugin().equals(p)).findFirst());
        }
    }

    private final ReleaseLookup lookup;

    public UpdateChecker(ReleaseLookup lookup) {
        this.lookup = lookup;
    }

    /** The releases of one repo, as the checker sees them (used by {@code /bgs install}). */
    public List<ReleaseInfo> releases(String repo) throws GitHubClient.LookupException {
        return lookup.releases(repo);
    }

    public Report check(List<BgsPlugin> plugins, UpdaterConfig config) {
        int major = plugins.stream()
                .filter(p -> p.repo().equals("core"))
                .findFirst()
                .flatMap(BgsPlugin::installed)
                .map(Version::major)
                .orElse(1);
        List<PluginStatus> out = new ArrayList<>();
        for (BgsPlugin p : plugins) {
            out.add(checkOne(p, config, major));
        }
        return new Report(Instant.now(), out);
    }

    PluginStatus checkOne(BgsPlugin p, UpdaterConfig config, int major) {
        Channel channel = config.channelFor(p);
        String pin = config.pinFor(p);
        List<ReleaseInfo> all;
        try {
            all = lookup.releases(p.repo());
        } catch (GitHubClient.LookupException e) {
            return new PluginStatus(p, channel, State.ERROR, Optional.empty(), pin, false, List.of(), e.getMessage());
        }
        // Never offer a release on another major: it may not work with this BGSCore (see docs/versioning.md).
        List<ReleaseInfo> usable = all.stream()
                .filter(r -> r.version().major() == major)
                .filter(r -> r.jar().isPresent())
                .toList();

        if (pin != null) {
            Optional<Version> pinned = Version.parse(pin);
            Optional<ReleaseInfo> target = pinned.flatMap(v -> usable.stream()
                    .filter(r -> r.version().equals(v)).findFirst());
            boolean matches = pinned.isPresent() && p.installed().map(v -> v.equals(pinned.get())).orElse(false);
            String error = target.isEmpty() && !matches ? "pinned version " + pin + " isn't released on GitHub" : "";
            return new PluginStatus(p, channel, State.PINNED, target, pin, matches, usable, error);
        }

        Optional<ReleaseInfo> newest = usable.stream()
                .filter(r -> channel == Channel.RC || r.version().isFinalRelease())
                .findFirst();
        if (newest.isEmpty()) {
            return new PluginStatus(p, channel, State.NO_RELEASES, Optional.empty(), null, false, usable, "");
        }
        if (p.installed().isEmpty()) {
            return new PluginStatus(p, channel, State.UNKNOWN_VERSION, newest, null, false, usable, "");
        }
        Version installed = p.installed().get();
        Version latest = newest.get().version();
        State state;
        if (latest.isNewerThan(installed)) {
            state = State.UPDATE_AVAILABLE;
        } else if (installed.isNewerThan(latest)) {
            state = State.AHEAD;
        } else {
            state = State.UP_TO_DATE;
        }
        return new PluginStatus(p, channel, state, newest, null, false, usable, "");
    }
}
