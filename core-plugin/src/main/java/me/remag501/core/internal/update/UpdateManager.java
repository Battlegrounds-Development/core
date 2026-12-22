package me.remag501.core.internal.update;

import me.remag501.core.internal.task.TaskManager;
import me.remag501.core.internal.update.BgsPluginRegistry.BgsPlugin;
import me.remag501.core.internal.update.UpdateChecker.PluginStatus;
import me.remag501.core.internal.update.UpdateChecker.Report;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.logging.Level;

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

    private final JavaPlugin core;
    private final TaskManager tasks;
    private final PluginManager plugins;
    private final UpdaterConfig config;
    private final BgsPluginRegistry registry;
    private final UpdateChecker checker;
    private final AtomicReference<Report> lastReport = new AtomicReference<>();
    private final AtomicBoolean checking = new AtomicBoolean();

    /**
     * @param tasks   Core's task system: every delay, repeat and off-main-thread step goes through it
     * @param plugins where to read the installed plugins from
     */
    public UpdateManager(JavaPlugin core, TaskManager tasks, PluginManager plugins, UpdaterConfig config) {
        this(core, tasks, plugins, config, new GitHubClient("https://api.github.com",
                "BGSCore-Updater/" + core.getPluginMeta().getVersion(),
                core.getDataFolder().toPath().resolve("updater-cache.json"))::releases);
    }

    /** {@code lookup} answers "which releases does this repo have"; tests pass a fake. */
    UpdateManager(JavaPlugin core, TaskManager tasks, PluginManager plugins, UpdaterConfig config,
                  UpdateChecker.ReleaseLookup lookup) {
        this.core = core;
        this.tasks = tasks;
        this.plugins = plugins;
        this.config = config;
        this.registry = new BgsPluginRegistry(config.repos());
        this.checker = new UpdateChecker(lookup);
    }

    /** Starts the startup check and the periodic re-check, as configured. */
    public void start() {
        if (!config.enabled()) {
            core.getLogger().info("Updater disabled in config.yml (updater.enabled: false).");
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
                core.getLogger().log(Level.WARNING, "Update check failed", e);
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

    private void logSummary(Report report) {
        List<String> lines = UpdateMessages.consoleSummary(report);
        if (lines.isEmpty()) {
            core.getLogger().info("All " + report.plugins().size() + " BGS plugins are up to date.");
        }
        lines.forEach(core.getLogger()::info);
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
                player.sendMessage(UpdateMessages.joinNotice(report));
            }
        });
    }

    // ------------------------------------------------------------------ commands

    /** {@code /bgs update [check | <plugin|all> [version]]} and {@code /bgs status}. */
    public final class UpdateCommand implements CommandExecutor, TabCompleter {
        @SuppressWarnings("java:S3516") // Bukkit contract: true = handled; false would print the usage line
        @Override
        public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
            if (args.length == 0) {
                showStatus(sender);
                return true;
            }
            String first = args[0].toLowerCase(Locale.ROOT);
            if (first.equals("check")) {
                sender.sendMessage(UpdateMessages.info("Checking GitHub…"));
                checkNow(report -> {
                    logSummary(report);
                    UpdateMessages.statusTable(report, false).forEach(sender::sendMessage);
                });
                return true;
            }
            withReport(sender, report -> manualUpdate(sender, report, first,
                    args.length > 1 ? args[1] : null));
            return true;
        }

        @Override
        public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
            if (args.length == 1) {
                List<String> out = new ArrayList<>(List.of("check", "all"));
                out.addAll(pluginNames());
                return filter(out, args[0]);
            }
            if (args.length == 2) {
                return filter(versionsOf(args[0]), args[1]);
            }
            return List.of();
        }
    }

    /** {@code /bgs versions <plugin> [page]}. */
    public final class VersionsCommand implements CommandExecutor, TabCompleter {
        @SuppressWarnings("java:S3516") // Bukkit contract: true = handled; false would print the usage line
        @Override
        public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
            if (args.length == 0) {
                sender.sendMessage(UpdateMessages.error("Usage: /bgs versions <plugin> [page]"));
                return true;
            }
            int page = 1;
            if (args.length > 1) {
                try {
                    page = Integer.parseInt(args[1]);
                } catch (NumberFormatException ignored) {
                    // page 1
                }
            }
            int p = page;
            withReport(sender, report -> {
                Optional<PluginStatus> s = statusOf(report, args[0]);
                if (s.isEmpty()) {
                    sender.sendMessage(UpdateMessages.error("Unknown BGS plugin '" + args[0] + "'. Try: "
                            + String.join(", ", pluginNames())));
                    return;
                }
                if (s.get().state() == UpdateChecker.State.ERROR) {
                    sender.sendMessage(UpdateMessages.error("Couldn't check " + s.get().plugin().name()
                            + ": " + s.get().error()));
                    return;
                }
                UpdateMessages.versions(s.get(), p).forEach(sender::sendMessage);
            });
            return true;
        }

        @Override
        public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
            return args.length == 1 ? filter(pluginNames(), args[0]) : List.of();
        }
    }

    /** {@code /bgs status}: same as {@code /bgs update} with no arguments. */
    public final class StatusCommand implements CommandExecutor {
        @SuppressWarnings("java:S3516") // Bukkit contract: true = handled; false would print the usage line
        @Override
        public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
            showStatus(sender);
            return true;
        }
    }

    private void showStatus(CommandSender sender) {
        Report report = lastReport.get();
        if (report == null) {
            sender.sendMessage(UpdateMessages.info("Checking GitHub…"));
            checkNow(r -> UpdateMessages.statusTable(r, false).forEach(sender::sendMessage));
            return;
        }
        UpdateMessages.statusTable(report, checking.get()).forEach(sender::sendMessage);
    }

    /** Uses the last report, or runs a check first if there isn't one yet. */
    private void withReport(CommandSender sender, Consumer<Report> action) {
        Report report = lastReport.get();
        if (report != null) {
            action.accept(report);
            return;
        }
        sender.sendMessage(UpdateMessages.info("Checking GitHub…"));
        checkNow(action);
    }

    private void manualUpdate(CommandSender sender, Report report, String which, String version) {
        if (which.equals("all")) {
            List<PluginStatus> todo = report.actionable();
            if (todo.isEmpty()) {
                sender.sendMessage(UpdateMessages.info("Every BGS plugin is up to date."));
                return;
            }
            for (PluginStatus s : todo) {
                sender.sendMessage(UpdateMessages.manualDownload(s.plugin(), s.target().orElseThrow()));
            }
            return;
        }
        Optional<PluginStatus> found = statusOf(report, which);
        if (found.isEmpty()) {
            sender.sendMessage(UpdateMessages.error("Unknown BGS plugin '" + which + "'. Try: "
                    + String.join(", ", pluginNames())));
            return;
        }
        PluginStatus s = found.get();
        if (s.state() == UpdateChecker.State.ERROR) {
            sender.sendMessage(UpdateMessages.error("Couldn't check " + s.plugin().name() + ": " + s.error()));
            return;
        }
        Optional<ReleaseInfo> target;
        if (version == null || version.equalsIgnoreCase("latest")) {
            target = s.target();
        } else if (version.equalsIgnoreCase("rc")) {
            target = s.releases().stream().findFirst();
        } else {
            Optional<Version> wanted = Version.parse(version);
            target = wanted.flatMap(v -> s.releases().stream().filter(r -> r.version().equals(v)).findFirst());
            if (target.isEmpty()) {
                sender.sendMessage(UpdateMessages.error("No release " + version + " of " + s.plugin().name()
                        + ". See /bgs versions " + s.plugin().shortName()));
                return;
            }
        }
        if (target.isEmpty()) {
            sender.sendMessage(UpdateMessages.info(s.plugin().name() + " has no release to install yet."));
            return;
        }
        if (version == null && !s.actionable()) {
            sender.sendMessage(UpdateMessages.info(s.plugin().name() + " " + s.plugin().installedText()
                    + " is already up to date."));
            return;
        }
        sender.sendMessage(UpdateMessages.manualDownload(s.plugin(), target.get()));
    }

    private Optional<PluginStatus> statusOf(Report report, String query) {
        return BgsPluginRegistry.find(report.plugins().stream().map(PluginStatus::plugin).toList(), query)
                .flatMap(p -> report.plugins().stream().filter(s -> s.plugin().equals(p)).findFirst());
    }

    private List<String> pluginNames() {
        Report report = lastReport.get();
        List<BgsPlugin> plugins = report != null
                ? report.plugins().stream().map(PluginStatus::plugin).toList()
                : installedPlugins();
        return plugins.stream().map(BgsPlugin::shortName).toList();
    }

    private List<String> versionsOf(String plugin) {
        Report report = lastReport.get();
        if (report == null) {
            return List.of("latest");
        }
        List<String> out = new ArrayList<>(List.of("latest", "rc"));
        statusOf(report, plugin).ifPresent(s -> s.releases().forEach(r -> out.add(r.version().toString())));
        return out;
    }

    private static List<String> filter(List<String> options, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(p)).toList();
    }

    /** For tests and {@code /bgs}: the latest report, if a check has finished. */
    public Optional<Report> lastReport() {
        return Optional.ofNullable(lastReport.get());
    }
}
