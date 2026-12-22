package me.remag501.core.internal.update;

import me.remag501.core.internal.task.TaskManager;
import me.remag501.core.internal.update.BgsPluginRegistry.BgsPlugin;
import me.remag501.core.internal.update.Installer.InstallException;
import me.remag501.core.internal.update.StagingArea.Staged;
import me.remag501.core.internal.update.UpdateChecker.PluginStatus;
import me.remag501.core.internal.update.UpdateChecker.Report;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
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
import java.util.logging.Logger;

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
    private static final String CORE_PLUGIN = "BGSCore";

    private final Logger logger;
    private final UpdaterSettings settings;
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
     * Everything is passed in by {@code CorePlugin}; the updater never holds the plugin itself.
     *
     * @param logger    where to log checks and installs
     * @param tasks     Core's task system: every delay, repeat and off-main-thread step goes through it
     * @param server    what the updater needs from the server
     * @param settings  the {@code updater:} section of config.yml, and where pins are saved
     * @param lookup    answers "which releases does this repo have": a {@link GitHubClient} on the
     *                  server, a fake in tests
     * @param installer downloads, verifies and stages jars
     */
    public UpdateManager(Logger logger, TaskManager tasks, ServerHooks server, UpdaterSettings settings,
                         UpdateChecker.ReleaseLookup lookup, Installer installer) {
        this.logger = logger;
        this.tasks = tasks;
        this.server = server;
        this.settings = settings;
        this.config = settings.load();
        this.registry = new BgsPluginRegistry(config.repos());
        this.checker = new UpdateChecker(lookup);
        this.installer = installer;
    }

    /** Starts the startup check and the periodic re-check, as configured. */
    public void start() {
        if (!config.enabled()) {
            logger.info("Updater disabled in config.yml (updater.enabled: false).");
            return;
        }
        List<Staged> staged = installer.area().list();
        if (!staged.isEmpty()) {
            logger.info(staged.size() + " update(s) still staged; they apply when the server stops: "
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
            logger.info("Staged updates are kept; they apply when the server stops (not on reload).");
            return;
        }
        applyStaged();
    }

    void applyStaged() {
        // The old jars are found in plugins/ by their plugin.yml name (see StagingArea#apply).
        // Paper's plugins/update folder: a jar there replaces the same-named jar at the next start.
        installer.area().apply(server.pluginsFolder(), server.updateFolder(), config.keepBackups())
                .forEach(logger::info);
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
                logger.log(Level.WARNING, "Update check failed", e);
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

    /** Staged updates, keyed by lower-case plugin name. */
    public Map<String, Staged> staged() {
        Map<String, Staged> out = new HashMap<>();
        installer.area().list().forEach(s -> out.put(s.plugin().toLowerCase(Locale.ROOT), s));
        return out;
    }

    /** Writes a check's result to the server log. */
    public void logSummary(Report report) {
        List<String> lines = UpdateMessageUtil.consoleSummary(report, staged());
        if (lines.isEmpty()) {
            logger.info("All " + report.plugins().size() + " BGS plugins are up to date.");
        }
        lines.forEach(logger::info);
    }

    /** Called by {@link UpdateListener} when a player joins: tells admins about pending updates. */
    public void notifyOnJoin(Player player) {
        Report report = lastReport.get();
        if (!config.enabled() || !config.notifyAdminsOnJoin() || report == null || !player.hasPermission(PERMISSION)) {
            return;
        }
        List<PluginStatus> todo = UpdateMessageUtil.notStaged(report.actionable(), staged());
        if (todo.isEmpty()) {
            return;
        }
        // Slightly later, so it isn't buried under join messages from other plugins.
        tasks.delay(60, () -> {
            if (player.isOnline()) {
                player.sendMessage(UpdateMessageUtil.joinNotice(todo, player.hasPermission(INSTALL_PERMISSION)));
            }
        });
    }

    // ------------------------------------------------------------------ used by the /bgs commands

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

    /** Short names of the plugins with a staged update. */
    public List<String> stagedNames() {
        return installer.area().list().stream().map(s -> shortNameOf(s.plugin())).toList();
    }

    /** Repos that are pinned in config.yml. */
    public List<String> pinnedRepos() {
        return new ArrayList<>(config.pins().keySet());
    }

    /** {@code /bgs unpin}: removes the pin, then re-checks. */
    public void unpin(CommandSender sender, PluginStatus s) {
        if (s.pin() == null) {
            sender.sendMessage(UpdateMessageUtil.info(s.plugin().name() + " isn't pinned."));
            return;
        }
        savePin(s.plugin(), null);
        sender.sendMessage(UpdateMessageUtil.info("Unpinned " + s.plugin().name()
                + ". It follows the " + config.channelFor(s.plugin()).name().toLowerCase(Locale.ROOT)
                + " channel again."));
        checkNow(r -> { });
    }

    /** {@code /bgs rollback}: stages the previous jar from backups (works offline). */
    public void rollback(CommandSender sender, String query) {
        Optional<BgsPlugin> p = BgsPluginRegistry.find(installedPlugins(), query);
        if (p.isEmpty()) {
            sender.sendMessage(unknown(query));
            return;
        }
        runExclusive(sender, () -> {
            try {
                Staged s = installer.stageRollback(p.get().name(), p.get().repo(), p.get().installedText(),
                        sender.getName());
                return List.of(UpdateMessageUtil.staged(s), UpdateMessageUtil.restartHint(shortNameOf(s.plugin())));
            } catch (InstallException e) {
                return List.of(UpdateMessageUtil.error("Can't roll back " + p.get().name() + ": " + e.getMessage()));
            }
        });
    }

    private Component unknown(String query) {
        return UpdateMessageUtil.error("Unknown BGS plugin '" + query + "'. Try: "
                + String.join(", ", pluginNames()));
    }

    /** One release to download and stage. */
    private record Job(BgsPlugin plugin, ReleaseInfo release) {
    }

    /** {@code /bgs update <plugin|all> [version]}: downloads, verifies and stages. */
    public void install(CommandSender sender, Report report, String which, String version) {
        Map<String, Staged> staged = staged();
        List<Job> jobs = new ArrayList<>();
        if (which.equals("all")) {
            for (PluginStatus s : UpdateMessageUtil.notStaged(report.actionable(), staged)) {
                jobs.add(new Job(s.plugin(), s.target().orElseThrow()));
            }
            if (jobs.isEmpty()) {
                sender.sendMessage(UpdateMessageUtil.info(staged.isEmpty()
                        ? "Every BGS plugin is up to date."
                        : "Nothing new to stage. Already staged: " + String.join(", ", staged.values().stream()
                                .map(s -> s.plugin() + " " + s.to()).toList())));
                return;
            }
        } else {
            Optional<PluginStatus> found = report.find(which);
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
        sender.sendMessage(UpdateMessageUtil.info("Downloading " + (jobs.size() == 1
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
                    out.add(UpdateMessageUtil.staged(st));
                    if (!result.missingDependencies().isEmpty()) {
                        out.add(UpdateMessageUtil.missingDependencies(st.plugin(), result.missingDependencies()));
                    }
                    logger.info(by + " staged " + st.plugin() + " " + st.from() + " -> " + st.to()
                            + " (sha256 " + st.sha256() + ")");
                    ok++;
                } catch (Installer.NeedsNewerCore e) {
                    out.add(UpdateMessageUtil.needsNewerCore(e.getMessage()));
                    logger.warning("Didn't stage " + e.getMessage());
                } catch (InstallException e) {
                    out.add(UpdateMessageUtil.error("Didn't stage " + j.plugin().name() + " " + j.release().version()
                            + ": " + e.getMessage()));
                    logger.warning("Couldn't stage " + j.plugin().name() + " " + j.release().version()
                            + ": " + e.getMessage());
                }
            }
            if (ok > 0) {
                out.add(UpdateMessageUtil.restartHint(jobs.size() == 1 ? jobs.get(0).plugin().shortName() : "all"));
            }
            return out;
        });
    }

    /** Works out which release {@code /bgs update <plugin> [version]} means, with warnings. */
    private Optional<Job> jobFor(CommandSender sender, PluginStatus s, String version, Staged alreadyStaged) {
        if (s.state() == UpdateChecker.State.ERROR) {
            sender.sendMessage(UpdateMessageUtil.error("Couldn't check " + s.plugin().name() + ": " + s.error()));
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
                sender.sendMessage(UpdateMessageUtil.error("No release " + version + " of " + s.plugin().name()
                        + ". See /bgs versions " + s.plugin().shortName()));
                return Optional.empty();
            }
        }
        if (target.isEmpty()) {
            sender.sendMessage(UpdateMessageUtil.info(s.plugin().name() + " has no release to install yet."));
            return Optional.empty();
        }
        ReleaseInfo r = target.get();
        if (!explicit && !s.actionable()) {
            sender.sendMessage(UpdateMessageUtil.info(s.plugin().name() + " " + s.plugin().installedText()
                    + " is already up to date."));
            return Optional.empty();
        }
        if (s.plugin().installed().map(r.version()::equals).orElse(false)) {
            sender.sendMessage(UpdateMessageUtil.info(s.plugin().name() + " " + r.version() + " is already installed."));
            return Optional.empty();
        }
        if (alreadyStaged != null && Version.parse(alreadyStaged.to()).map(r.version()::equals).orElse(false)) {
            sender.sendMessage(UpdateMessageUtil.info(s.plugin().name() + " " + r.version()
                    + " is already staged; restart to apply."));
            return Optional.empty();
        }
        if (s.plugin().installed().map(v -> v.isNewerThan(r.version())).orElse(false)) {
            sender.sendMessage(UpdateMessageUtil.warn("Downgrading " + s.plugin().name() + " "
                    + s.plugin().installedText() + " -> " + r.version()
                    + ": data or config written by the newer version may not load."));
        }
        if (s.pin() != null && Version.parse(s.pin()).map(p -> !p.equals(r.version())).orElse(true)) {
            sender.sendMessage(UpdateMessageUtil.warn(s.plugin().name() + " is pinned to " + s.pin()
                    + "; /bgs pin " + s.plugin().shortName() + " " + r.version() + " to keep this version."));
        }
        return Optional.of(new Job(s.plugin(), r));
    }

    /** {@code /bgs update cancel <plugin|all>}. */
    public void cancel(CommandSender sender, String which) {
        if (which == null) {
            sender.sendMessage(UpdateMessageUtil.error("Usage: /bgs update cancel <plugin|all>"));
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
            sender.sendMessage(UpdateMessageUtil.info("Nothing staged for " + which + "."));
            return;
        }
        for (Staged s : targets) {
            try {
                installer.area().cancel(s.plugin());
                sender.sendMessage(UpdateMessageUtil.info("Cancelled " + s.plugin() + " " + s.to() + "."));
            } catch (IOException e) {
                sender.sendMessage(UpdateMessageUtil.error("Couldn't cancel " + s.plugin() + ": " + e.getMessage()));
            }
        }
    }

    /** {@code /bgs pin}: holds a plugin on a version (default: the installed one), then re-checks. */
    public void pin(CommandSender sender, PluginStatus s, String version) {
        String v = version != null ? version : s.plugin().installedText();
        Optional<Version> parsed = Version.parse(v);
        if (parsed.isEmpty()) {
            sender.sendMessage(UpdateMessageUtil.error("'" + v + "' isn't a version. Example: /bgs pin "
                    + s.plugin().shortName() + " 1.3.0"));
            return;
        }
        savePin(s.plugin(), parsed.get().toString());
        sender.sendMessage(UpdateMessageUtil.info("Pinned " + s.plugin().name() + " to " + parsed.get()
                + ". It won't be reported as outdated until /bgs unpin " + s.plugin().shortName() + "."));
        boolean released = s.releases().stream().anyMatch(r -> r.version().equals(parsed.get()));
        boolean installed = s.plugin().installed().map(parsed.get()::equals).orElse(false);
        if (!installed && released) {
            sender.sendMessage(UpdateMessageUtil.info(parsed.get() + " isn't installed yet: /bgs update "
                    + s.plugin().shortName() + " " + parsed.get()));
        } else if (!installed) {
            sender.sendMessage(UpdateMessageUtil.warn(parsed.get() + " isn't a release on GitHub."));
        }
        checkNow(r -> { });
    }

    /** Writes a pin to config.yml (null removes it) and reloads the updater settings. */
    private void savePin(BgsPlugin plugin, String version) {
        config = settings.savePin(plugin.repo(), plugin.name(), version);
    }

    /** Runs slow work (downloads, file copies) off the main thread, one job at a time. */
    private void runExclusive(CommandSender sender, java.util.function.Supplier<List<Component>> work) {
        if (!installing.compareAndSet(false, true)) {
            sender.sendMessage(UpdateMessageUtil.error("Another update is being downloaded; try again in a moment."));
            return;
        }
        tasks.async(() -> {
            try {
                List<Component> out;
                try {
                    out = work.get();
                } catch (RuntimeException e) {
                    logger.log(Level.WARNING, "Update failed", e);
                    out = List.of(UpdateMessageUtil.error("Update failed: " + e.getMessage()));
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
        Plugin bgsCore = server.plugins().getPlugin(CORE_PLUGIN);
        return bgsCore == null ? null : Version.parse(bgsCore.getPluginMeta().getVersion()).orElse(null);
    }

    private java.util.Set<String> installedPluginNames() {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (Plugin p : server.plugins().getPlugins()) {
            out.add(p.getName());
        }
        return out;
    }

    /** BGS plugins (built-in map and {@code updater.repos}) that aren't on this server, by repo name. */
    public List<String> installable() {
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

    /** {@code /bgs install <plugin> [version|latest|rc]}: stages a BGS plugin that isn't installed yet. */
    public void installNew(CommandSender sender, String query, String version) {
        List<String> available = installable();
        String repo = available.stream().filter(r -> r.equalsIgnoreCase(query) || registry.nameOf(r)
                .map(n -> n.equalsIgnoreCase(query)).orElse(false)).findFirst().orElse(null);
        if (repo == null) {
            boolean installed = BgsPluginRegistry.find(installedPlugins(), query).isPresent();
            sender.sendMessage(installed
                    ? UpdateMessageUtil.info(query + " is already installed; use /bgs update " + query + ".")
                    : UpdateMessageUtil.error("Unknown BGS plugin '" + query + "'. Installable: "
                            + String.join(", ", available)));
            return;
        }
        String pluginName = registry.nameOf(repo).orElseThrow();
        UpdaterConfig cfg = config;
        Version coreVersion = installedCoreVersion();
        java.util.Set<String> pluginNames = installedPluginNames();
        String by = sender.getName();
        sender.sendMessage(UpdateMessageUtil.info("Looking up " + pluginName + " on GitHub…"));
        runExclusive(sender, () -> {
            try {
                ReleaseInfo release = pickRelease(repo, pluginName, version, cfg, coreVersion);
                Installer.Result result = installer.stage(pluginName, repo, null, release, by, coreVersion,
                        pluginNames);
                List<Component> out = new ArrayList<>(List.of(UpdateMessageUtil.staged(result.staged())));
                if (!result.missingDependencies().isEmpty()) {
                    out.add(UpdateMessageUtil.missingDependencies(pluginName, result.missingDependencies()));
                }
                out.add(UpdateMessageUtil.restartHint(repo));
                logger.info(by + " staged a new install of " + pluginName + " " + release.version());
                return out;
            } catch (Installer.NeedsNewerCore e) {
                return List.of(UpdateMessageUtil.needsNewerCore(e.getMessage()));
            } catch (InstallException e) {
                return List.of(UpdateMessageUtil.error("Can't install " + pluginName + ": " + e.getMessage()));
            }
        });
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

    private static String key(PluginStatus s) {
        return s.plugin().name().toLowerCase(Locale.ROOT);
    }

    private String shortNameOf(String pluginName) {
        return installedPlugins().stream().filter(p -> p.name().equalsIgnoreCase(pluginName))
                .map(BgsPlugin::shortName).findFirst()
                .orElse(BgsPluginRegistry.DEFAULT_REPOS.getOrDefault(pluginName, pluginName));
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
