package me.remag501.core.internal.update;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the installed BGS plugins and the GitHub repo each one is released from.
 *
 * <p>A plugin is a BGS plugin when its {@code plugin.yml} {@code website} points at a repo in the
 * Battlegrounds-Development org, or when its name is in the fallback map (for jars built before
 * the {@code website} field existed, or configured under {@code updater.repos}).
 */
public final class BgsPluginRegistry {

    public static final String ORG = "Battlegrounds-Development";

    private static final Pattern WEBSITE = Pattern.compile(
            "^https?://github\\.com/" + ORG + "/([A-Za-z0-9_.-]+?)(?:\\.git)?/?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern REPO_NAME = Pattern.compile("^[A-Za-z0-9_.-]{1,100}$");

    /** Built-in plugin name to repo map. */
    public static final Map<String, String> DEFAULT_REPOS = Map.of(
            "BGSCore", "core",
            "BGSPerks", "perks",
            "BGSReputation", "reputation",
            "BGSAdventure", "adventure",
            "BGSItems", "items",
            "BGSArmor", "armor",
            "BGSBunker", "bunker",
            "slop", "slop");

    /** What the registry needs to know about an installed plugin. */
    public record Installed(String name, String version, String website) {
    }

    /** An installed BGS plugin. {@code version} is empty if its version string isn't a BGS version. */
    public record BgsPlugin(String name, String repo, String installedText, Optional<Version> installed) {

        /** The short name used in commands: the repo name, e.g. {@code adventure}. */
        public String shortName() {
            return repo;
        }
    }

    private final Map<String, String> repos;

    /** {@code extraRepos} (from config) adds to or overrides the built-in map. */
    public BgsPluginRegistry(Map<String, String> extraRepos) {
        Map<String, String> merged = new LinkedHashMap<>();
        DEFAULT_REPOS.forEach((k, v) -> merged.put(k.toLowerCase(Locale.ROOT), v));
        extraRepos.forEach((k, v) -> {
            if (REPO_NAME.matcher(v).matches()) {
                merged.put(k.toLowerCase(Locale.ROOT), v);
            }
        });
        this.repos = merged;
    }

    /** The BGS plugins among {@code installed}, sorted with BGSCore first. */
    public List<BgsPlugin> resolve(List<Installed> installed) {
        List<BgsPlugin> out = new ArrayList<>();
        for (Installed p : installed) {
            repoFor(p).ifPresent(repo -> out.add(
                    new BgsPlugin(p.name(), repo, p.version(), Version.parse(p.version()))));
        }
        out.sort(Comparator.comparing((BgsPlugin p) -> !p.repo().equals("core"))
                .thenComparing(p -> p.name().toLowerCase(Locale.ROOT)));
        return out;
    }

    Optional<String> repoFor(Installed p) {
        if (p.website() != null) {
            Matcher m = WEBSITE.matcher(p.website().trim());
            if (m.matches()) {
                return Optional.of(m.group(1));
            }
        }
        return Optional.ofNullable(repos.get(p.name().toLowerCase(Locale.ROOT)));
    }

    /** Finds a plugin by repo name ({@code adventure}), plugin name ({@code BGSAdventure}) or {@code core}. */
    public static Optional<BgsPlugin> find(List<BgsPlugin> plugins, String query) {
        String q = query.toLowerCase(Locale.ROOT);
        return plugins.stream()
                .filter(p -> p.repo().equalsIgnoreCase(q) || p.name().equalsIgnoreCase(q))
                .findFirst();
    }
}
