package me.remag501.bgscore;

import me.remag501.bgscore.api.command.CommandService;
import me.remag501.bgscore.api.event.EventService;
import me.remag501.bgscore.api.task.TaskService;
import me.remag501.bgscore.internal.event.EventManager;
import me.remag501.bgscore.internal.task.TaskManager;
import me.remag501.bgscore.internal.event.EventRegistry;
import me.remag501.bgscore.internal.event.GlobalListener;
import me.remag501.bgscore.internal.command.CommandManager;
import me.remag501.bgscore.internal.task.HeartbeatService;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public class BGSCore extends JavaPlugin {

    // Internal references
    private HeartbeatService heartbeat;

    @Override
    public void onEnable() {
        // 1. Initialize logic
        this.heartbeat = new HeartbeatService();
        this.heartbeat.runTaskTimer(this, 0L, 1L);

        EventRegistry eventRegistry = new EventRegistry();

        TaskManager taskManager = new TaskManager(heartbeat);
        EventManager eventManager = new EventManager(eventRegistry);
        CommandManager commandManager = new CommandManager();

        // 2. REGISTER SERVICES
        var sm = getServer().getServicesManager();

        sm.register(TaskService.class, taskManager, this, ServicePriority.Normal);
        sm.register(EventService.class, eventManager, this, ServicePriority.Normal);
        sm.register(CommandService.class, commandManager, this, ServicePriority.Normal);

        // 3. Setup commands
        CommandManager commandRouter = new CommandManager();
        getCommand("bgs").setExecutor(commandRouter);
        getCommand("bgs").setTabCompleter(commandRouter);

        getServer().getPluginManager().registerEvents(new GlobalListener(eventRegistry), this);

        getLogger().info("BGS Core Engine: Services Registered.");
    }

    @Override
    public void onDisable() {
        if (heartbeat != null) {
            heartbeat.getRegistry().getAllTasks().clear();
        }
        // Services are automatically unregistered by Bukkit when the plugin disables!
    }
}