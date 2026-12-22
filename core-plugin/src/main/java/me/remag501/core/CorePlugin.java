package me.remag501.core;

import io.th0rgal.oraxen.mechanics.MechanicsManager;
import me.remag501.core.api.ability.AbilityService;
import me.remag501.core.api.combat.AttributeService;
import me.remag501.core.api.combat.CombatStatsService;
import me.remag501.core.api.command.CommandService;
import me.remag501.core.api.event.EventService;
import me.remag501.core.api.namespace.NamespaceService;
import me.remag501.core.api.oraxen.OraxenService;
import me.remag501.core.api.task.TaskService;
import me.remag501.core.internal.ability.AbilityManager;
import me.remag501.core.internal.combat.AttributeManager;
import me.remag501.core.internal.combat.CombatManager;
import me.remag501.core.internal.combat.CombatMathListener;
import me.remag501.core.internal.event.EventManager;
import me.remag501.core.internal.namespace.NamespaceManager;
import me.remag501.core.internal.oraxen.BgsMechanicFactory;
import me.remag501.core.internal.oraxen.OraxenManager;
import me.remag501.core.internal.task.TaskManager;
import me.remag501.core.internal.event.EventRegistry;
import me.remag501.core.internal.event.GlobalListener;
import me.remag501.core.internal.command.CommandManager;
import me.remag501.core.internal.task.HeartbeatService;
import me.remag501.core.internal.task.TaskRegistry;
import me.remag501.core.internal.update.Downloader;
import me.remag501.core.internal.update.GitHubClient;
import me.remag501.core.internal.update.Installer;
import me.remag501.core.internal.update.ServerHooks;
import me.remag501.core.internal.update.StagingArea;
import me.remag501.core.internal.update.UpdateListener;
import me.remag501.core.internal.update.UpdateManager;
import me.remag501.core.internal.update.command.InstallCommand;
import me.remag501.core.internal.update.command.PinCommand;
import me.remag501.core.internal.update.command.RollbackCommand;
import me.remag501.core.internal.update.command.StatusCommand;
import me.remag501.core.internal.update.command.UnpinCommand;
import me.remag501.core.internal.update.command.UpdateCommand;
import me.remag501.core.internal.update.command.VersionsCommand;
import me.remag501.core.internal.update.UpdaterSettings;
import me.remag501.core.internal.weapon.WeaponManager;
import org.bukkit.Bukkit;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.nio.file.Path;

public class CorePlugin extends JavaPlugin {

    private TaskRegistry taskRegistry;
    private UpdateManager updateManager;
    private TaskManager taskManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        // 1. Initialize the internal "Data Buckets" (Registries)
        EventRegistry eventRegistry = new EventRegistry();
        this.taskRegistry = new TaskRegistry(); // Shared by Heartbeat and TaskManager

        // Initialize the internal "Logic Engines"
        AbilityManager abilityManager = new AbilityManager();

        // It needs the logic (ability) and the data (registry)
        // Internal references
        HeartbeatService heartbeat = new HeartbeatService(abilityManager, taskRegistry);

        // Now 'heartbeat' is fully formed and ready to be injected
        taskManager = new TaskManager(heartbeat, taskRegistry);
        EventManager eventManager = new EventManager(eventRegistry);
        CommandManager commandManager = new CommandManager(getPluginMeta().getVersion());
        NamespaceManager namespaceManager = new NamespaceManager();
        AttributeManager attributeManager = new AttributeManager(namespaceManager);
        CombatManager combatManager = new CombatManager();
        WeaponManager weaponManager = new WeaponManager(this, taskManager);
        OraxenManager oraxenManager = new OraxenManager();

        // Fire it up
        heartbeat.runTaskTimer(this, 0L, 1L);

        // Register oraxen mechanic factory
        MechanicsManager.registerMechanicFactory("bgs", new BgsMechanicFactory("bgs"), true);

        // Using a lambda for a clean listener registration
        Bukkit.getPluginManager().registerEvents(new org.bukkit.event.Listener() {
            @org.bukkit.event.EventHandler
            public void onMechanicRegister(io.th0rgal.oraxen.api.events.OraxenNativeMechanicsRegisteredEvent event) {
                // "bgs" is the key used in Mechanics: in your YAML
                io.th0rgal.oraxen.mechanics.MechanicsManager.registerMechanicFactory(
                        "bgs",
                        new BgsMechanicFactory("bgs"),
                        true
                );
                // Important: Tell Oraxen to reload items so the new mechanic is applied to them
                io.th0rgal.oraxen.api.OraxenItems.loadItems();
            }
        }, this);


        // 2. REGISTER SERVICES
        var sm = getServer().getServicesManager();

        sm.register(TaskService.class, taskManager, this, ServicePriority.Normal);
        sm.register(EventService.class, eventManager, this, ServicePriority.Normal);
        sm.register(CommandService.class, commandManager, this, ServicePriority.Normal);
        sm.register(AbilityService.class, abilityManager, this, ServicePriority.Normal);
        sm.register(NamespaceService.class, namespaceManager, this, ServicePriority.Normal);
        sm.register(AttributeService.class, attributeManager, this, ServicePriority.Normal);
        sm.register(CombatStatsService.class, combatManager, this, ServicePriority.Normal);
        sm.register(OraxenService.class, oraxenManager, this, ServicePriority.Normal);

        // 3. Setup commands
        getCommand("bgs").setExecutor(commandManager);
        getCommand("bgs").setTabCompleter(commandManager);

        // 4. Updater: checks GitHub for newer BGS plugin releases, tells admins, and installs on command
        //    (staged updates are swapped in from onDisable when the server stops)
        String userAgent = "BGSCore-Updater/" + getPluginMeta().getVersion();
        Path dataFolder = getDataFolder().toPath();
        GitHubClient github = new GitHubClient(GitHubClient.API, userAgent, dataFolder.resolve("updater-cache.json"));
        Installer installer = new Installer(new Downloader(Downloader.RELEASE_PREFIX, userAgent),
                new StagingArea(dataFolder));
        ServerHooks serverHooks = new ServerHooks(getServer().getPluginManager(), getServer()::isStopping,
                dataFolder.toAbsolutePath().getParent(), getServer().getUpdateFolderFile().toPath());
        updateManager = new UpdateManager(getLogger(), taskManager, serverHooks,
                new UpdaterSettings(this::getConfig, this::saveConfig), github::releases, installer);
        commandManager.registerSubcommand("update", new UpdateCommand(updateManager), UpdateManager.PERMISSION);
        commandManager.registerSubcommand("status", new StatusCommand(updateManager), UpdateManager.PERMISSION);
        commandManager.registerSubcommand("versions", new VersionsCommand(updateManager), UpdateManager.PERMISSION);
        commandManager.registerSubcommand("pin", new PinCommand(updateManager), UpdateManager.INSTALL_PERMISSION);
        commandManager.registerSubcommand("unpin", new UnpinCommand(updateManager), UpdateManager.INSTALL_PERMISSION);
        commandManager.registerSubcommand("rollback", new RollbackCommand(updateManager), UpdateManager.INSTALL_PERMISSION);
        commandManager.registerSubcommand("install", new InstallCommand(updateManager), UpdateManager.INSTALL_PERMISSION);
        updateManager.start();

        getServer().getPluginManager().registerEvents(new GlobalListener(eventRegistry), this);
        getServer().getPluginManager().registerEvents(new CombatMathListener(combatManager), this);
        getServer().getPluginManager().registerEvents(new UpdateListener(updateManager), this);

        getLogger().info("BGS Core Engine: Services Registered.");
    }

    @Override
    public void onDisable() {
        if (updateManager != null) {
            updateManager.stop();
        }
        if (taskManager != null) {
            taskManager.shutdown();
        }
        taskRegistry.getAllTasks().clear();
        // Services are automatically unregistered by Bukkit when the plugin disables!
    }
}