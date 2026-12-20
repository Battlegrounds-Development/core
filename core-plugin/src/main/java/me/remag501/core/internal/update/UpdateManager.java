package me.remag501.core.internal.update;

import me.remag501.core.internal.task.TaskManager;
import me.remag501.core.internal.update.BgsPluginRegistry.BgsPlugin;
import me.remag501.core.internal.update.Installer.InstallException;
import me.remag501.core.internal.update.StagingArea.Staged;
import me.remag501.core.internal.update.UpdateChecker.PluginStatus;
import me.remag501.core.internal.update.UpdateChecker.Report;
import net.kyori.adventure.text.Component;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Bukkit side of the updater.
 *
 * <ul>
 *   <li>Checks run off the main thread; results go back to the main thread before anything is
 *       sent to players. A failed check never affects the server.</li>
 *   <li>Installs only happen when an admin runs a command (never on their own). A jar is
 *       downloaded and verified off the main thread, staged in {@code plugins/BGSCore/updates},
 *       and swapped in when the server stops.</li>
 * </ul>
 */
public final class UpdateManager {

    public static final String PERMISSION = "bgs.update";
    public static final String INSTALL_PERMISSION = "bgs.update.install";

    private static final String PERIODIC_CHECK = "updater-periodic-check";

    private final JavaPlugin core;
    private final TaskManager tasks;
    private final ServerHooks server;
    private volatile UpdaterConfig config;
    private final BgsPluginRegistry registry;
    private final UpdateChecker checker;
    private final Installer installer;
    private final AtomicReference<Report> lastReport = new AtomicReference<>();
    private final AtomicBoolean checking = new AtomicBoolean();
    private final AtomicBoolean installing = new AtomicBoolean();

    /**
     * @param tasks  Core's task system: every delay, repeat and off-main-thread step goes through it
     * @param server what the updater needs from the server
     */
    public UpdateManager(JavaPlugin core, TaskManager tasks, ServerHooks server, UpdaterConfig config) {
        this(core, tasks, server, config,
                new GitHubClient("https://api.github.com", userAgent(core),
                        core.getDataFolder().toPath().resolve("updater-cache.json"))::releases,
                new Downloader(Downloader.RELEASE_PREFIX, userAgent(core)));
    }

    /** Tests pass a fake release lookup and a downloader pointed at a local server. */
    UpdateManager(JavaPlugin core, TaskManager tasks, ServerHooks server, UpdaterConfig config,
                  UpdateChecker.ReleaseLookup lookup, Downloader downloader) {
        this.core = core;
        this.tasks = tasks;
        this.server = server;
        this.config = config;
        this.registry = new BgsPluginRegistry(config.repos());
        this.checker = new UpdateChecker(lookup);
        this.installer = new Installer(downloader, new StagingArea(core.getDataFolder().toPath()));
    }

    private static String userAgent(JavaPlugin core) {
        return "BGSCore-Updater/" + core.getPluginMeta().getVersion();
    }

    /** Starts the startup check and the periodic re-check, as configured. */
    public void start() {
        if (!config.enabled()) {
            core.getLogger().info("Updater disabled in config.yml (updater.enabled: false).");
            return;
        }
        List<Staged> staged = installer.area().list();
        if (!staged.isEmpty()) {
            core.getLogger().info(staged.size() + " update(s) still staged; they apply when the server stops: "
                    + String.join(", ", staged.stream().map(s -> s.plugin() + " " + s.to()).toList()));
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

    /**
     * Called from BGSCore's onDisable. When the server is stopping (not on /reload), staged
     * updates are swapped in. BGSCore is disabled after every plugin that depends on it.
     */
    public void stop() {
        tasks.stopTask(TaskManager.CORE_OWNER, PERIODIC_CHECK);
        if (installer.area().list().isEmpty()) {
            return;
        }
        if (!server.stopping().getAsBoolean()) {
            core.getLogger().info("Staged updates are kept; they apply when the server stops (not on reload).");
            return;
        }
        applyStaged();
    }

    void applyStaged() {
        // The old jars are found in plugins/ by their plugin.yml name (see StagingArea#apply).
        Path pluginsDir = core.getDataFolder().toPath().toAbsolutePath().getParent();
        // Paper's plugins/update folder: a jar there replaces the same-named jar at the next start.
        Path updateFolder = server.updateFolder();
        installer.area().apply(pluginsDir, updateFolder, config.keepBackups())
                .forEach(core.getLogger()::info);
    }

    /** Runs a check off the main thread; {@code done} is called on the main thread. */
    public void checkNow(Consumer<Report> done) {
        if (!checking.compareAndSet(false, true)) {
            return;
        }
        List<BgsPlugin> plugins = installedPlugins(); // plugin list is read on the main thread
        UpdaterConfig cfg = config;
        tasks.async(() -> {
            Report report;
            try {
                report = checker.check(plugins, cfg);
            } catch (RuntimeException e) {
                core.getLogger().log(Level.WARNING, "Update check failed", e);
                checking.set(false);
                return;
            }
            lastReport.set(report);
            tasks.runOnMain(() -> done.accept(report));
            checking.set(false); // after the reply is queued, so "not busy" means "reply on its way"
        });
    }

    private List<BgsPlugin> installedPlugins() {
        List<BgsPluginRegistry.Installed> installed = new ArrayList<>();
        for (Plugin p : server.plugins().getPlugins()) {
            var meta = p.getPluginMeta();
            installed.add(new BgsPluginRegistry.Installed(meta.getName(), meta.getVersion(), meta.getWebsite()));
        }
        return registry.resolve(installed);
    }

    private Map<String, Staged> staged() {
        Map<String, Staged> out = new HashMap<>();
        installer.area().list().forEach(s -> out.put(s.plugin().toLowerCase(Locale.ROOT), s));
        return out;
    }

    private void logSummary(Report report) {
        List<String> lines = UpdateMessages.consoleSummary(report, staged());
        if (lines.isEmpty()) {
            core.getLogger().info("All " + report.plugins().size() + " BGS plugins are up to date.");
        }
        lines.forEach(core.getLogger()::info);
    }

    /** Called by {@link UpdateListener} when a player joins: tells admins about pending updates. */
    public void notifyOnJoin(Player player) {
        Report report = lastReport.get();
        if (!config.enabled() || !config.notifyAdminsOnJoin() || report == null || !player.hasPermission(PERMISSION)) {
            return;
        }
        List<PluginStatus> todo = UpdateMessages.notStaged(report.actionable(), staged());
        if (todo.isEmpty()) {
            return;
        }
        // Slightly later, so it isn't buried under join messages from other plugins.
        tasks.delay(60, () -> {
            if (player.isOnline()) {
                player.sendMessage(UpdateMessages.joinNotice(todo, player.hasPermission(INSTALL_PERMISSION)));
            }
        });
    }

    // ------------------------------------------------------------------ commands

    /** {@code /bgs update [check | cancel <plugin|all> | <plugin|all> [version|latest|rc]]}. */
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
                    UpdateMessages.statusTable(report, staged(), false).forEach(sender::sendMessage);
                });
                return true;
            }
            if (!requireInstall(sender)) {
                return true;
            }
            if (first.equals("cancel")) {
                cancel(sender, args.length > 1 ? args[1] : null);
                return true;
            }
            String version = args.length > 1 ? args[1] : null;
            withReport(sender, report -> install(sender, report, first, version));
            return true;
        }

        @Override
        public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
            if (args.length == 1) {
                List<String> out = new ArrayList<>(List.of("check"));
                if (sender.hasPermission(INSTALL_PERMISSION)) {
                    out.addAll(List.of("all", "cancel"));
                    out.addAll(pluginNames());
                }
                return filter(out, args[0]);
            }
            if (args.length == 2 && sender.hasPermission(INSTALL_PERMISSION)) {
                if (args[0].equalsIgnoreCase("cancel")) {
                    List<String> out = new ArrayList<>(List.of("all"));
                    installer.area().list().forEach(s -> out.add(shortNameOf(s.plugin())));
                    return filter(out, args[1]);
                }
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
            withPlugin(sender, args[0], s -> UpdateMessages.versions(s, staged().get(key(s)), p)
                    .forEach(sender::sendMessage));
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

    /** {@code /bgs pin <plugin> [version]}: hold a plugin on a version (default: the installed one). */
    public final class PinCommand implements CommandExecutor, TabCompleter {
        @SuppressWarnings("java:S3516") // Bukkit contract: true = handled; false would print the usage line
        @Override
        public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
            if (args.length == 0) {
                sender.sendMessage(UpdateMessages.error("Usage: /bgs pin <plugin> [version]"));
                return true;
            }
            withPlugin(sender, args[0], s -> pin(sender, s, args.length > 1 ? args[1] : null));
            return true;
        }

        @Override
        public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
            if (args.length == 1) {
                return filter(pluginNames(), args[0]);
            }
            return args.length == 2 ? filter(versionsOf(args[0]).stream()
                    .filter(v -> !v.equals("latest") && !v.equals("rc")).toList(), args[1]) : List.of();
        }
    }

    /** {@code /bgs unpin <plugin>}. */
    public final class UnpinCommand implements CommandExecutor, TabCompleter {
        @SuppressWarnings("java:S3516") // Bukkit contract: true = handled; false would print the usage line
        @Override
        public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
            if (args.length == 0) {
                sender.sendMessage(UpdateMessages.error("Usage: /bgs unpin <plugin>"));
                return true;
            }
            withPlugin(sender, args[0], s -> {
                if (s.pin() == null) {
                    sender.sendMessage(UpdateMessages.info(s.plugin().name() + " isn't pinned."));
                    return;
                }
                savePin(s.plugin(), null);
                sender.sendMessage(UpdateMessages.info("Unpinned " + s.plugin().name()
                        + ". It follows the " + config.channelFor(s.plugin()).name().toLowerCase(Locale.ROOT)
                        + " channel again."));
                checkNow(r -> { });
            });
            return true;
        }

        @Override
        public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
            return args.length == 1 ? filter(new ArrayList<>(config.pins().keySet()), args[0]) : List.of();
        }
    }

    /** {@code /bgs rollback <plugin>}: stage the previous jar from backups (works offline). */
    public final class RollbackCommand implements CommandExecutor, TabCompleter {
        @SuppressWarnings("java:S3516") // Bukkit contract: true = handled; false would print the usage line
        @Override
        public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
            if (args.length == 0) {
                sender.sendMessage(UpdateMessages.error("Usage: /bgs rollback <plugin>"));
                return true;
            }
            Optional<BgsPlugin> p = BgsPluginRegistry.find(installedPlugins(), args[0]);
            if (p.isEmpty()) {
                sender.sendMessage(unknown(args[0]));
                return true;
            }
            runExclusive(sender, () -> {
                try {
                    Staged s = installer.stageRollback(p.get().name(), p.get().repo(), p.get().installedText(),
                            sender.getName());
                    return List.of(UpdateMessages.staged(s), UpdateMessages.restartHint(shortNameOf(s.plugin())));
                } catch (InstallException e) {
                    return List.of(UpdateMessages.error("Can't roll back " + p.get().name() + ": " + e.getMessage()));
                }
            });
            return true;
        }

        @Override
        public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
            return args.length == 1 ? filter(pluginNames(), args[0]) : List.of();
        }
    }

    // ------------------------------------------------------------------ actions

    private boolean requireInstall(CommandSender sender) {
        if (sender.hasPermission(INSTALL_PERMISSION)) {
            return true;
        }
        sender.sendMessage(UpdateMessages.error("You need " + INSTALL_PERMISSION + " to install or change updates."));
        return false;
    }

    private void showStatus(CommandSender sender) {
        Report report = lastReport.get();
        if (report == null) {
            sender.sendMessage(UpdateMessages.info("Checking GitHub…"));
            checkNow(r -> UpdateMessages.statusTable(r, staged(), false).forEach(sender::sendMessage));
            return;
        }
        UpdateMessages.statusTable(report, staged(), checking.get()).forEach(sender::sendMessage);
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

    private void withPlugin(CommandSender sender, String query, Consumer<PluginStatus> action) {
        withReport(sender, report -> {
            Optional<PluginStatus> s = statusOf(report, query);
            if (s.isEmpty()) {
                sender.sendMessage(unknown(query));
            } else if (s.get().state() == UpdateChecker.State.ERROR) {
                sender.sendMessage(UpdateMessages.error("Couldn't check " + s.get().plugin().name() + ": "
                        + s.get().error()));
            } else {
                action.accept(s.get());
            }
        });
    }

    private Component unknown(String query) {
        return UpdateMessages.error("Unknown BGS plugin '" + query + "'. Try: " + String.join(", ", pluginNames()));
    }

    /** One release to download and stage. */
    private record Job(BgsPlugin plugin, ReleaseInfo release) {
    }

    private void install(CommandSender sender, Report report, String which, String version) {
        Map<String, Staged> staged = staged();
        List<Job> jobs = new ArrayList<>();
        if (which.equals("all")) {
            for (PluginStatus s : UpdateMessages.notStaged(report.actionable(), staged)) {
                jobs.add(new Job(s.plugin(), s.target().orElseThrow()));
            }
            if (jobs.isEmpty()) {
                sender.sendMessage(UpdateMessages.info(staged.isEmpty()
                        ? "Every BGS plugin is up to date."
                        : "Nothing new to stage. Already staged: " + String.join(", ", staged.values().stream()
                                .map(s -> s.plugin() + " " + s.to()).toList())));
                return;
            }
        } else {
            Optional<PluginStatus> found = statusOf(report, which);
            if (found.isEmpty()) {
                sender.sendMessage(unknown(which));
                return;
            }
            PluginStatus s = found.get();
            Optional<Job> job = jobFor(sender, s, version, staged.get(key(s)));
            if (job.isEmpty()) {
                return;
            }
            jobs.add(job.get());
        }
        sender.sendMessage(UpdateMessages.info("Downloading " + (jobs.size() == 1
                ? jobs.get(0).plugin().name() + " " + jobs.get(0).release().version()
                : jobs.size() + " updates") + "…"));
        String by = sender.getName();
        Version coreVersion = installedCoreVersion();
        java.util.Set<String> pluginNames = installedPluginNames();
        runExclusive(sender, () -> {
            List<Component> out = new ArrayList<>();
            int ok = 0;
            for (Job j : jobs) {
                try {
                    Installer.Result result = installer.stage(j.plugin().name(), j.plugin().repo(),
                            j.plugin().installedText(), j.release(), by, coreVersion, pluginNames);
                    Staged st = result.staged();
                    out.add(UpdateMessages.staged(st));
                    if (!result.missingDependencies().isEmpty()) {
                        out.add(UpdateMessages.missingDependencies(st.plugin(), result.missingDependencies()));
                    }
                    core.getLogger().info(by + " staged " + st.plugin() + " " + st.from() + " -> " + st.to()
                            + " (sha256 " + st.sha256() + ")");
                    ok++;
                } catch (Installer.NeedsNewerCore e) {
                    out.add(UpdateMessages.needsNewerCore(e.getMessage()));
                    core.getLogger().warning("Didn't stage " + e.getMessage());
                } catch (InstallException e) {
                    out.add(UpdateMessages.error("Didn't stage " + j.plugin().name() + " " + j.release().version()
                            + ": " + e.getMessage()));
                    core.getLogger().warning("Couldn't stage " + j.plugin().name() + " " + j.release().version()
                            + ": " + e.getMessage());
                }
            }
            if (ok > 0) {
                out.add(UpdateMessages.restartHint(jobs.size() == 1 ? jobs.get(0).plugin().shortName() : "all"));
            }
            return out;
        });
    }

    /** Works out which release {@code /bgs update <plugin> [version]} means, with warnings. */
    private Optional<Job> jobFor(CommandSender sender, PluginStatus s, String version, Staged alreadyStaged) {
        if (s.state() == UpdateChecker.State.ERROR) {
            sender.sendMessage(UpdateMessages.error("Couldn't check " + s.plugin().name() + ": " + s.error()));
            return Optional.empty();
        }
        Optional<ReleaseInfo> target;
        boolean explicit = version != null && !version.equalsIgnoreCase("latest");
        if (!explicit) {
            target = s.target();
        } else if (version.equalsIgnoreCase("rc")) {
            target = s.releases().stream().findFirst();
        } else {
            Optional<Version> wanted = Version.parse(version);
            target = wanted.flatMap(v -> s.releases().stream().filter(r -> r.version().equals(v)).findFirst());
            if (target.isEmpty()) {
                sender.sendMessage(UpdateMessages.error("No release " + version + " of " + s.plugin().name()
                        + ". See /bgs versions " + s.plugin().shortName()));
                return Optional.empty();
            }
        }
        if (target.isEmpty()) {
            sender.sendMessage(UpdateMessages.info(s.plugin().name() + " has no release to install yet."));
            return Optional.empty();
        }
        ReleaseInfo r = target.get();
        if (!explicit && !s.actionable()) {
            sender.sendMessage(UpdateMessages.info(s.plugin().name() + " " + s.plugin().installedText()
                    + " is already up to date."));
            return Optional.empty();
        }
        if (s.plugin().installed().map(r.version()::equals).orElse(false)) {
            sender.sendMessage(UpdateMessages.info(s.plugin().name() + " " + r.version() + " is already installed."));
            return Optional.empty();
        }
        if (alreadyStaged != null && Version.parse(alreadyStaged.to()).map(r.version()::equals).orElse(false)) {
            sender.sendMessage(UpdateMessages.info(s.plugin().name() + " " + r.version()
                    + " is already staged; restart to apply."));
            return Optional.empty();
        }
        if (s.plugin().installed().map(v -> v.isNewerThan(r.version())).orElse(false)) {
            sender.sendMessage(UpdateMessages.warn("Downgrading " + s.plugin().name() + " "
                    + s.plugin().installedText() + " -> " + r.version()
                    + ": data or config written by the newer version may not load."));
        }
        if (s.pin() != null && Version.parse(s.pin()).map(p -> !p.equals(r.version())).orElse(true)) {
            sender.sendMessage(UpdateMessages.warn(s.plugin().name() + " is pinned to " + s.pin()
                    + "; /bgs pin " + s.plugin().shortName() + " " + r.version() + " to keep this version."));
        }
        return Optional.of(new Job(s.plugin(), r));
    }

    private void cancel(CommandSender sender, String which) {
        if (which == null) {
            sender.sendMessage(UpdateMessages.error("Usage: /bgs update cancel <plugin|all>"));
            return;
        }
        List<Staged> targets = new ArrayList<>();
        for (Staged s : installer.area().list()) {
            if (which.equalsIgnoreCase("all") || which.equalsIgnoreCase(s.plugin())
                    || which.equalsIgnoreCase(s.repo())) {
                targets.add(s);
            }
        }
        if (targets.isEmpty()) {
            sender.sendMessage(UpdateMessages.info("Nothing staged for " + which + "."));
            return;
        }
        for (Staged s : targets) {
            try {
                installer.area().cancel(s.plugin());
                sender.sendMessage(UpdateMessages.info("Cancelled " + s.plugin() + " " + s.to() + "."));
            } catch (IOException e) {
                sender.sendMessage(UpdateMessages.error("Couldn't cancel " + s.plugin() + ": " + e.getMessage()));
            }
        }
    }

    private void pin(CommandSender sender, PluginStatus s, String version) {
        String v = version != null ? version : s.plugin().installedText();
        Optional<Version> parsed = Version.parse(v);
        if (parsed.isEmpty()) {
            sender.sendMessage(UpdateMessages.error("'" + v + "' isn't a version. Example: /bgs pin "
                    + s.plugin().shortName() + " 1.3.0"));
            return;
        }
        savePin(s.plugin(), parsed.get().toString());
        sender.sendMessage(UpdateMessages.info("Pinned " + s.plugin().name() + " to " + parsed.get()
                + ". It won't be reported as outdated until /bgs unpin " + s.plugin().shortName() + "."));
        boolean released = s.releases().stream().anyMatch(r -> r.version().equals(parsed.get()));
        boolean installed = s.plugin().installed().map(parsed.get()::equals).orElse(false);
        if (!installed && released) {
            sender.sendMessage(UpdateMessages.info(parsed.get() + " isn't installed yet: /bgs update "
                    + s.plugin().shortName() + " " + parsed.get()));
        } else if (!installed) {
            sender.sendMessage(UpdateMessages.warn(parsed.get() + " isn't a release on GitHub."));
        }
        checkNow(r -> { });
    }

    /** Writes a pin to config.yml (null removes it) and reloads the updater settings. */
    private void savePin(BgsPlugin plugin, String version) {
        String path = "updater.pins." + plugin.repo().toLowerCase(Locale.ROOT);
        // Drop a pin set by plugin name too, so the two can't disagree.
        core.getConfig().set("updater.pins." + plugin.name().toLowerCase(Locale.ROOT), null);
        core.getConfig().set(path, version); // null removes it
        core.saveConfig();
        config = UpdaterConfig.from(core.getConfig().getConfigurationSection("updater"));
    }

    /** Runs slow work (downloads, file copies) off the main thread, one job at a time. */
    private void runExclusive(CommandSender sender, java.util.function.Supplier<List<Component>> work) {
        if (!installing.compareAndSet(false, true)) {
            sender.sendMessage(UpdateMessages.error("Another update is being downloaded; try again in a moment."));
            return;
        }
        tasks.async(() -> {
            try {
                List<Component> out;
                try {
                    out = work.get();
                } catch (RuntimeException e) {
                    core.getLogger().log(Level.WARNING, "Update failed", e);
                    out = List.of(UpdateMessages.error("Update failed: " + e.getMessage()));
                }
                List<Component> messages = out;
                tasks.runOnMain(() -> messages.forEach(sender::sendMessage));
            } finally {
                installing.set(false); // after the reply is queued
            }
        });
    }

    /** The running BGSCore version, read on the main thread. */
    private Version installedCoreVersion() {
        return Version.parse(core.getPluginMeta().getVersion()).orElse(null);
    }

    private java.util.Set<String> installedPluginNames() {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (Plugin p : Bukkit.getPluginManager().getPlugins()) {
            out.add(p.getName());
        }
        return out;
    }

    /** BGS plugins (built-in map and {@code updater.repos}) that aren't on this server, by repo name. */
    List<String> installable() {
        java.util.Set<String> installed = new java.util.HashSet<>();
        installedPlugins().forEach(p -> installed.add(p.repo().toLowerCase(Locale.ROOT)));
        java.util.TreeMap<String, String> out = new java.util.TreeMap<>();
        registry.known().forEach((name, repo) -> {
            if (!installed.contains(repo.toLowerCase(Locale.ROOT))) {
                out.put(repo, name);
            }
        });
        return new ArrayList<>(out.keySet());
    }

    /** {@code /bgs install [plugin] [version|latest|rc]}: add a BGS plugin that isn't installed yet. */
    public final class InstallCommand implements CommandExecutor, TabCompleter {
        @SuppressWarnings("java:S3516") // Bukkit contract: true = handled; false would print the usage line
        @Override
        public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
            List<String> available = installable();
            if (args.length == 0) {
                sender.sendMessage(UpdateMessages.installable(available));
                return true;
            }
            String repo = available.stream().filter(r -> r.equalsIgnoreCase(args[0]) || registry.nameOf(r)
                    .map(n -> n.equalsIgnoreCase(args[0])).orElse(false)).findFirst().orElse(null);
            if (repo == null) {
                boolean installed = BgsPluginRegistry.find(installedPlugins(), args[0]).isPresent();
                sender.sendMessage(installed
                        ? UpdateMessages.info(args[0] + " is already installed; use /bgs update " + args[0] + ".")
                        : UpdateMessages.error("Unknown BGS plugin '" + args[0] + "'. Installable: "
                                + String.join(", ", available)));
                return true;
            }
            String pluginName = registry.nameOf(repo).orElseThrow();
            String version = args.length > 1 ? args[1] : null;
            UpdaterConfig cfg = config;
            Version coreVersion = installedCoreVersion();
            java.util.Set<String> pluginNames = installedPluginNames();
            String by = sender.getName();
            sender.sendMessage(UpdateMessages.info("Looking up " + pluginName + " on GitHub…"));
            runExclusive(sender, () -> {
                try {
                    ReleaseInfo release = pickRelease(repo, pluginName, version, cfg, coreVersion);
                    Installer.Result result = installer.stage(pluginName, repo, null, release, by, coreVersion,
                            pluginNames);
                    List<Component> out = new ArrayList<>(List.of(UpdateMessages.staged(result.staged())));
                    if (!result.missingDependencies().isEmpty()) {
                        out.add(UpdateMessages.missingDependencies(pluginName, result.missingDependencies()));
                    }
                    out.add(UpdateMessages.restartHint(repo));
                    core.getLogger().info(by + " staged a new install of " + pluginName + " " + release.version());
                    return out;
                } catch (Installer.NeedsNewerCore e) {
                    return List.of(UpdateMessages.needsNewerCore(e.getMessage()));
                } catch (InstallException e) {
                    return List.of(UpdateMessages.error("Can't install " + pluginName + ": " + e.getMessage()));
                }
            });
            return true;
        }

        @Override
        public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
            if (args.length == 1) {
                return filter(installable(), args[0]);
            }
            return args.length == 2 ? filter(List.of("latest", "rc"), args[1]) : List.of();
        }
    }

    /** Off the main thread: the release {@code /bgs install} means, on BGSCore's major. */
    private ReleaseInfo pickRelease(String repo, String pluginName, String version, UpdaterConfig cfg,
                                    Version coreVersion) throws InstallException {
        List<ReleaseInfo> releases;
        try {
            releases = checker.releases(repo);
        } catch (GitHubClient.LookupException e) {
            throw new InstallException(e.getMessage());
        }
        int major = coreVersion == null ? 1 : coreVersion.major();
        List<ReleaseInfo> usable = releases.stream()
                .filter(r -> r.version().major() == major && r.jar().isPresent()).toList();
        BgsPlugin probe = new BgsPlugin(pluginName, repo, "", Optional.empty());
        Optional<ReleaseInfo> pick;
        if (version == null || version.equalsIgnoreCase("latest")) {
            boolean rc = cfg.channelFor(probe) == UpdaterConfig.Channel.RC;
            pick = usable.stream().filter(r -> rc || r.version().isFinalRelease()).findFirst();
        } else if (version.equalsIgnoreCase("rc")) {
            pick = usable.stream().findFirst();
        } else {
            Optional<Version> wanted = Version.parse(version);
            pick = usable.stream().filter(r -> wanted.map(r.version()::equals).orElse(false)).findFirst();
        }
        return pick.orElseThrow(() -> new InstallException(version == null
                ? "it has no release for BGSCore " + major + ".x yet"
                : "there's no release " + version + " (see its Releases page on GitHub)"));
    }

    private Optional<PluginStatus> statusOf(Report report, String query) {
        return BgsPluginRegistry.find(report.plugins().stream().map(PluginStatus::plugin).toList(), query)
                .flatMap(p -> report.plugins().stream().filter(s -> s.plugin().equals(p)).findFirst());
    }

    private static String key(PluginStatus s) {
        return s.plugin().name().toLowerCase(Locale.ROOT);
    }

    private String shortNameOf(String pluginName) {
        return installedPlugins().stream().filter(p -> p.name().equalsIgnoreCase(pluginName))
                .map(BgsPlugin::shortName).findFirst()
                .orElse(BgsPluginRegistry.DEFAULT_REPOS.getOrDefault(pluginName, pluginName));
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

    StagingArea area() {
        return installer.area();
    }

    /** For tests: whether a check or a download is still running. */
    boolean busy() {
        return checking.get() || installing.get();
    }
}
