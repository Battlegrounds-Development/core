package me.remag501.bgscore;

import me.remag501.bgscore.api.TaskHelper;
import me.remag501.bgscore.api.EventBus;
import me.remag501.bgscore.bus.GlobalListener;
import me.remag501.bgscore.api.RootCommandRouter;
import me.remag501.bgscore.heartbeat.HeartbeatService;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public class BGSCore extends JavaPlugin {

    // Internal references
    private HeartbeatService heartbeat;
    private TaskHelper taskHelper;
    private EventBus eventBus;
    private RootCommandRouter commandRouter;

    @Override
    public void onEnable() {
        // 1. Initialize logic
        this.heartbeat = new HeartbeatService();
        this.heartbeat.runTaskTimer(this, 0L, 1L);
        this.eventBus = new EventBus();
        this.taskHelper = new TaskHelper(eventBus, heartbeat);

        // 2. REGISTER SERVICES (The "Fix")
        // We register the specific classes, not the whole BGSCore instance
        var sm = getServer().getServicesManager();

        sm.register(TaskHelper.class, this.taskHelper, this, ServicePriority.Normal);
        sm.register(EventBus.class, this.eventBus, this, ServicePriority.Normal);
        sm.register(RootCommandRouter.class, this.commandRouter, this, ServicePriority.Normal);

        // 3. Setup commands
        this.commandRouter = new RootCommandRouter();
        getCommand("bgs").setExecutor(this.commandRouter);
        getCommand("bgs").setTabCompleter(this.commandRouter);

        getServer().getPluginManager().registerEvents(new GlobalListener(eventBus), this);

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