package me.remag501.bgscore;

import me.remag501.bgscore.api.ability.AbilityService;
import me.remag501.bgscore.api.combat.AttributeService;
import me.remag501.bgscore.api.combat.CombatStatsService;
import me.remag501.bgscore.api.command.CommandService;
import me.remag501.bgscore.api.event.EventService;
import me.remag501.bgscore.api.namespace.NamespaceService;
import me.remag501.bgscore.api.task.TaskService;
import me.remag501.bgscore.internal.ability.AbilityManager;
import me.remag501.bgscore.internal.combat.AttributeManager;
import me.remag501.bgscore.internal.combat.CombatManager;
import me.remag501.bgscore.internal.combat.CombatMathListener;
import me.remag501.bgscore.internal.event.EventManager;
import me.remag501.bgscore.internal.namespace.NamespaceManager;
import me.remag501.bgscore.internal.task.TaskManager;
import me.remag501.bgscore.internal.event.EventRegistry;
import me.remag501.bgscore.internal.event.GlobalListener;
import me.remag501.bgscore.internal.command.CommandManager;
import me.remag501.bgscore.internal.task.HeartbeatService;
import me.remag501.bgscore.internal.task.TaskRegistry;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public class BGSCore extends JavaPlugin {

    private TaskRegistry taskRegistry;

    @Override
    public void onEnable() {
        // 1. Initialize the internal "Data Buckets" (Registries)
        EventRegistry eventRegistry = new EventRegistry();
        this.taskRegistry = new TaskRegistry(); // Shared by Heartbeat and TaskManager

        // Initialize the internal "Logic Engines"
        AbilityManager abilityManager = new AbilityManager();

        // It needs the logic (ability) and the data (registry)
        // Internal references
        HeartbeatService heartbeat = new HeartbeatService(abilityManager, taskRegistry);

        // Now 'heartbeat' is fully formed and ready to be injected
        TaskManager taskManager = new TaskManager(heartbeat, taskRegistry);
        EventManager eventManager = new EventManager(eventRegistry);
        CommandManager commandManager = new CommandManager();
        NamespaceManager namespaceManager = new NamespaceManager();
        AttributeManager attributeManager = new AttributeManager(namespaceManager);
        CombatManager combatManager = new CombatManager();

        // 5. Fire it up
        heartbeat.runTaskTimer(this, 0L, 1L);

        // 2. REGISTER SERVICES
        var sm = getServer().getServicesManager();

        sm.register(TaskService.class, taskManager, this, ServicePriority.Normal);
        sm.register(EventService.class, eventManager, this, ServicePriority.Normal);
        sm.register(CommandService.class, commandManager, this, ServicePriority.Normal);
        sm.register(AbilityService.class, abilityManager, this, ServicePriority.Normal);
        sm.register(NamespaceService.class, namespaceManager, this, ServicePriority.Normal);
        sm.register(AttributeService.class, attributeManager, this, ServicePriority.Normal);
        sm.register(CombatStatsService.class, combatManager, this, ServicePriority.Normal);

        // 3. Setup commands
        getCommand("bgs").setExecutor(commandManager);
        getCommand("bgs").setTabCompleter(commandManager);

        getServer().getPluginManager().registerEvents(new GlobalListener(eventRegistry), this);
        getServer().getPluginManager().registerEvents(new CombatMathListener(combatManager), this);

        getLogger().info("BGS Core Engine: Services Registered.");
    }

    @Override
    public void onDisable() {
        taskRegistry.getAllTasks().clear();
        // Services are automatically unregistered by Bukkit when the plugin disables!
    }
}