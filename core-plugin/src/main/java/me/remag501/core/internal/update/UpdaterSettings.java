package me.remag501.core.internal.update;

import org.bukkit.configuration.ConfigurationSection;

import java.util.Locale;
import java.util.function.Supplier;

/**
 * Reads the {@code updater:} section of BGSCore's config.yml and writes pins back to it.
 * {@code CorePlugin} passes in its config and save action, so the updater never holds the plugin.
 */
public final class UpdaterSettings {

    private final Supplier<? extends ConfigurationSection> root;
    private final Runnable save;

    /**
     * @param root the whole config.yml (e.g. {@code plugin::getConfig})
     * @param save writes it to disk (e.g. {@code plugin::saveConfig})
     */
    public UpdaterSettings(Supplier<? extends ConfigurationSection> root, Runnable save) {
        this.root = root;
        this.save = save;
    }

    public UpdaterConfig load() {
        return UpdaterConfig.from(root.get().getConfigurationSection("updater"));
    }

    /**
     * Pins {@code repo} to {@code version} ({@code null} removes the pin), saves config.yml and
     * returns the reloaded settings. A pin set by plugin name is dropped, so the two can't disagree.
     */
    public UpdaterConfig savePin(String repo, String pluginName, String version) {
        ConfigurationSection cfg = root.get();
        cfg.set("updater.pins." + pluginName.toLowerCase(Locale.ROOT), null);
        cfg.set("updater.pins." + repo.toLowerCase(Locale.ROOT), version); // null removes it
        save.run();
        return load();
    }
}
