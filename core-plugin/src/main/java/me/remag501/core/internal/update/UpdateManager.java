package me.remag501.core.internal.update;

import me.remag501.core.internal.task.TaskManager;
import me.remag501.core.internal.update.BgsPluginRegistry.BgsPlugin;
import me.remag501.core.internal.update.UpdateChecker.PluginStatus;
import me.remag501.core.internal.update.UpdateChecker.Report;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Bukkit side of the updater (phase 1: check and notify, no downloads).
 *
 * <p>Checks run off the main thread; results are handed back to the main thread before anything
 * is sent to players. A failed check never affects the server: it is logged and shown in
 * {@code /bgs update}.
 */
public final class UpdateManager {

    public static final String PERMISSION = "bgs.update";

    private static final String PERIODIC_CHECK = "updater-periodic-check";

    private final Logger logger;
    private final TaskManager tasks;
    private final PluginManager plugins;
    private final UpdaterConfig config;
    private final BgsPluginRegistry registry;
    private final UpdateChecker checker;
    private final AtomicReference<Report> lastReport = new AtomicReference<>();
    private final AtomicBoolean checking = new AtomicBoolean();

    /**
     * Everything is passed in by {@code CorePlugin}; the updater never holds the plugin itself.
     *
     * @param logger  where to log check results
     * @param tasks   Core's task system: every delay, repeat and off-main-thread step goes through it
     * @param plugins where to read the installed plugins from
     * @param lookup  answers "which releases does this repo have": a {@link GitHubClient} on the
     *                server, a fake in tests
     */
    public UpdateManager(Logger logger, TaskManager tasks, PluginManager plugins, UpdaterConfig config,
                         UpdateChecker.ReleaseLookup lookup) {
        this.logger = logger;
        this.tasks = tasks;
        this.plugins = plugins;
        this.config = config;
        this.registry = new BgsPluginRegistry(config.repos());
        this.checker = new UpdateChecker(lookup);
    }

    /** Starts the startup check and the periodic re-check, as configured. */
    public void start() {
        if (!config.enabled()) {
            logger.info("Updater disabled in config.yml (updater.enabled: false).");
            return;
        }
        if (config.checkOnStartup()) {
            // One tick later, so every plugin has finished enabling and reports its real version.
            tasks.delay(1, () -> checkNow(this::logSummary));
        }
        if (config.checkIntervalHours() > 0) {
            int ticks = (int) Math.min(Integer.MAX_VALUE, config.checkIntervalHours() * 60L * 60L * 20L);
            tasks.subscribe(TaskManager.CORE_OWNER, PERIODIC_CHECK, ticks, ticks, elapsed -> {
                checkNow(this::logSummary);
                return false;
            });
        }
    }

    public void stop() {
        tasks.stopTask(TaskManager.CORE_OWNER, PERIODIC_CHECK);
    }

    /** Runs a check off the main thread; {@code done} is called on the main thread. */
    public void checkNow(Consumer<Report> done) {
        if (!checking.compareAndSet(false, true)) {
            return;
        }
        List<BgsPlugin> plugins = installedPlugins(); // plugin list is read on the main thread
        tasks.async(() -> {
            Report report;
            try {
                report = checker.check(plugins, config);
            } catch (RuntimeException e) {
                logger.log(Level.WARNING, "Update check failed", e);
                checking.set(false);
                return;
            }
            lastReport.set(report);
            // Queue the result before clearing the flag, so "not busy" means the result is on its way.
            tasks.runOnMain(() -> done.accept(report));
            checking.set(false);
        });
    }

    /** True while a check is running. Tests wait for this before reading results. */
    boolean busy() {
        return checking.get();
    }

    private List<BgsPlugin> installedPlugins() {
        List<BgsPluginRegistry.Installed> installed = new ArrayList<>();
        for (Plugin p : plugins.getPlugins()) {
            var meta = p.getPluginMeta();
            installed.add(new BgsPluginRegistry.Installed(meta.getName(), meta.getVersion(), meta.getWebsite()));
        }
        return registry.resolve(installed);
    }

    /** Writes a check's result to the server log. */
    public void logSummary(Report report) {
        List<String> lines = UpdateMessageUtil.consoleSummary(report);
        if (lines.isEmpty()) {
            logger.info("All " + report.plugins().size() + " BGS plugins are up to date.");
        }
        lines.forEach(logger::info);
    }

    /** Called by {@link UpdateListener} when a player joins: tells admins about pending updates. */
    public void notifyOnJoin(Player player) {
        Report report = lastReport.get();
        if (!config.enabled() || !config.notifyAdminsOnJoin() || report == null || report.actionable().isEmpty()
                || !player.hasPermission(PERMISSION)) {
            return;
        }
        // Slightly later, so it isn't buried under join messages from other plugins.
        tasks.delay(60, () -> {
            if (player.isOnline()) {
                player.sendMessage(UpdateMessageUtil.joinNotice(report));
            }
        });
    }

    /** True while a check is running. */
    public boolean isChecking() {
        return checking.get();
    }

    /** Short names of the BGS plugins, from the last report or else the installed plugins. */
    public List<String> pluginNames() {
        Report report = lastReport.get();
        List<BgsPlugin> list = report != null
                ? report.plugins().stream().map(PluginStatus::plugin).toList()
                : installedPlugins();
        return list.stream().map(BgsPlugin::shortName).toList();
    }

    /** For tests and {@code /bgs}: the latest report, if a check has finished. */
    public Optional<Report> lastReport() {
        return Optional.ofNullable(lastReport.get());
    }
}
