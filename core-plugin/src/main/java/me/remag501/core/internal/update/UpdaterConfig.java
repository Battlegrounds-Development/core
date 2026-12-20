package me.remag501.core.internal.update;

import org.bukkit.configuration.ConfigurationSection;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The {@code updater:} section of {@code plugins/BGSCore/config.yml}. Keys missing from the server's
 * file fall back to the defaults in the jar's config.yml, which Bukkit loads for us.
 */
public record UpdaterConfig(
        boolean enabled,
        int checkIntervalHours,
        Channel defaultChannel,
        Map<String, Channel> channels,
        Map<String, String> pins,
        int keepBackups) {

    /** Which releases a plugin follows. */
    public enum Channel {
        /** Final releases only. */
        RELEASE,
        /** Final releases and release candidates, whichever is newer. */
        RC;

        /** {@code rc} or {@code release}; anything else means {@code fallback}. */
        static Channel parse(String s, Channel fallback) {
            if ("rc".equalsIgnoreCase(s)) {
                return RC;
            }
            return "release".equalsIgnoreCase(s) ? RELEASE : fallback;
        }
    }

    public static UpdaterConfig from(ConfigurationSection s) {
        Channel def = Channel.parse(s.getString("default-channel"), Channel.RELEASE);
        Map<String, Channel> channels = new LinkedHashMap<>();
        section(s, "channels").forEach((k, v) -> channels.put(k, Channel.parse(v, def)));
        return new UpdaterConfig(
                s.getBoolean("enabled"),
                Math.max(0, s.getInt("check-interval-hours")),
                def,
                channels,
                section(s, "pins"),
                Math.max(1, s.getInt("keep-backups")));
    }

    /** A map section, keys lower-cased, blank values left out. */
    private static Map<String, String> section(ConfigurationSection parent, String key) {
        Map<String, String> out = new LinkedHashMap<>();
        ConfigurationSection s = parent.getConfigurationSection(key);
        if (s != null) {
            for (String k : s.getKeys(false)) {
                String v = s.getString(k);
                if (v != null && !v.isBlank()) {
                    out.put(k.toLowerCase(Locale.ROOT), v.trim());
                }
            }
        }
        return out;
    }

    /** The channel for a plugin, by repo name (e.g. {@code adventure}). */
    public Channel channelFor(BgsPluginRegistry.BgsPlugin p) {
        return channels.getOrDefault(p.repo().toLowerCase(Locale.ROOT), defaultChannel);
    }

    /** The pinned version for a plugin, by repo name, or null. */
    public String pinFor(BgsPluginRegistry.BgsPlugin p) {
        return pins.get(p.repo().toLowerCase(Locale.ROOT));
    }
}
