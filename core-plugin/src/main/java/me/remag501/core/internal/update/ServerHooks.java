package me.remag501.core.internal.update;

import org.bukkit.plugin.PluginManager;

import java.nio.file.Path;
import java.util.function.BooleanSupplier;

/**
 * What the updater needs from the server, passed in by {@code CorePlugin} so the updater never
 * calls {@code Bukkit.*} statically.
 *
 * @param plugins       where to read the installed plugins from
 * @param stopping      true while the server is shutting down (staged updates apply only then)
 * @param pluginsFolder the {@code plugins/} folder whose jars get replaced
 * @param updateFolder  Paper's {@code plugins/update} folder, the fallback when a jar is locked
 */
public record ServerHooks(PluginManager plugins, BooleanSupplier stopping, Path pluginsFolder, Path updateFolder) {
}
