package me.remag501.core.internal.update;

import org.bukkit.configuration.ConfigurationSection;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** The {@code updater:} section of {@code plugins/BGSCore/config.yml}. */
public record UpdaterConfig(
        boolean enabled,
        boolean checkOnStartup,
        int checkIntervalHours,
        boolean notifyAdminsOnJoin,
        Channel defaultChannel,
        Map<String, Channel> channels,
        Map<String, String> pins,
        Map<String, String> repos) {

    /** Which releases a plugin follows. */
    public enum Channel {
        /** Final releases only. */
        RELEASE,
        /** Final releases and release candidates, whichever is newer. */
        RC;

        static Channel parse(String s, Channel fallback) {
            if (s == null) {
                return fallback;
            }
            return switch (s.trim().toLowerCase(Locale.ROOT)) {
                case "rc", "candidate", "prerelease" -> RC;
                case "release", "stable" -> RELEASE;
                default -> fallback;
            };
        }
    }

    public static UpdaterConfig defaults() {
        return new UpdaterConfig(true, true, 6, true, Channel.RELEASE, Map.of(), Map.of(), Map.of());
    }

    public static UpdaterConfig from(ConfigurationSection s) {
        if (s == null) {
            return defaults();
        }
        Channel def = Channel.parse(s.getString("default-channel"), Channel.RELEASE);
        Map<String, Channel> channels = new LinkedHashMap<>();
        section(s, "channels").forEach((k, v) -> channels.put(k.toLowerCase(Locale.ROOT), Channel.parse(v, def)));
        Map<String, String> pins = new LinkedHashMap<>();
        section(s, "pins").forEach((k, v) -> pins.put(k.toLowerCase(Locale.ROOT), v));
        return new UpdaterConfig(
                s.getBoolean("enabled", true),
                s.getBoolean("check-on-startup", true),
                Math.max(0, s.getInt("check-interval-hours", 6)),
                s.getBoolean("notify-admins-on-join", true),
                def,
                channels,
                pins,
                section(s, "repos"));
    }

    private static Map<String, String> section(ConfigurationSection parent, String key) {
        Map<String, String> out = new LinkedHashMap<>();
        ConfigurationSection s = parent.getConfigurationSection(key);
        if (s != null) {
            for (String k : s.getKeys(false)) {
                String v = s.getString(k);
                if (v != null && !v.isBlank()) {
                    out.put(k, v.trim());
                }
            }
        }
        return out;
    }

    /** The channel for a plugin, looked up by repo name or plugin name. */
    public Channel channelFor(BgsPluginRegistry.BgsPlugin p) {
        Channel c = channels.get(p.repo().toLowerCase(Locale.ROOT));
        if (c == null) {
            c = channels.get(p.name().toLowerCase(Locale.ROOT));
        }
        return c == null ? defaultChannel : c;
    }

    /** The pinned version for a plugin, if any. */
    public String pinFor(BgsPluginRegistry.BgsPlugin p) {
        String v = pins.get(p.repo().toLowerCase(Locale.ROOT));
        return v != null ? v : pins.get(p.name().toLowerCase(Locale.ROOT));
    }
}
