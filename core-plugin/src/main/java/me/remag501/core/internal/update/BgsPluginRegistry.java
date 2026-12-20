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
 * Battlegrounds-Development org, or when its name is in {@link #DEFAULT_REPOS} (jars built before
 * the {@code website} field existed).
 */
public final class BgsPluginRegistry {

    public static final String ORG = "Battlegrounds-Development";

    private static final Pattern WEBSITE = Pattern.compile(
            "^https?://github\\.com/" + ORG + "/([A-Za-z0-9_.-]+?)(?:\\.git)?/?$", Pattern.CASE_INSENSITIVE);

    /** Plugin name to repo, for jars without a {@code website}. */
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

    /** An installed BGS plugin; commands name it by {@code repo} (e.g. {@code adventure}). {@code installed} is empty if its version string isn't a BGS version. */
    public record BgsPlugin(String name, String repo, String installedText, Optional<Version> installed) {
    }

    private final Map<String, String> repos = new LinkedHashMap<>();

    public BgsPluginRegistry() {
        DEFAULT_REPOS.forEach((k, v) -> repos.put(k.toLowerCase(Locale.ROOT), v));
    }

    /** Every known plugin name (lower case) to its repo: built-in plus {@code updater.repos}. */
    public Map<String, String> known() {
        Map<String, String> out = new LinkedHashMap<>();
        DEFAULT_REPOS.forEach(out::put);
        repos.forEach((lower, repo) -> {
            if (!out.containsValue(repo)) {
                out.put(lower, repo);
            }
        });
        return out;
    }

    /** The plugin name released from {@code repo}, e.g. {@code adventure -> BGSAdventure}. */
    public Optional<String> nameOf(String repo) {
        return known().entrySet().stream()
                .filter(e -> e.getValue().equalsIgnoreCase(repo))
                .map(Map.Entry::getKey)
                .findFirst();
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
