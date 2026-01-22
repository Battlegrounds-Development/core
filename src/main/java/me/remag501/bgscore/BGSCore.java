package me.remag501.bgscore;

import me.remag501.bgscore.api.TaskHelper;
import me.remag501.bgscore.bus.EventBus;
import me.remag501.bgscore.bus.GlobalListener;
import me.remag501.bgscore.bus.SubscriptionBuilder;
import me.remag501.bgscore.heartbeat.HeartbeatService;
import org.bukkit.Bukkit;
import org.bukkit.event.Event;
import org.bukkit.plugin.java.JavaPlugin;

public class BGSCore extends JavaPlugin {

    private static BGSCore instance; // The "Singleton" reference
    private HeartbeatService heartbeat;
    private TaskHelper taskHelper;
    private EventBus eventBus;

    @Override
    public void onEnable() {
        instance = this;

        // 1. Start the engine
        this.heartbeat = new HeartbeatService();
        this.heartbeat.runTaskTimer(this, 0L, 1L);

        // 2. Instantiate the helper with the engine
        this.taskHelper = new TaskHelper(this.heartbeat);

        this.eventBus = new EventBus();

        getServer().getPluginManager().registerEvents(new GlobalListener(), this);

        getLogger().info("=================================");
        getLogger().info("   BGS Core Engine: ONLINE       ");
        getLogger().info("   Heartbeat: 20 ticks/sec       ");
        getLogger().info("=================================");
    }

    @Override
    public void onDisable() {
        // Safe cleanup: Clear all tasks on shutdown
        if (heartbeat != null) {
            heartbeat.getRegistry().getAllTasks().clear();
        }
        getLogger().info("BGS Core Engine: SHUTDOWN");
    }

    /**
     * The gateway for other plugins to access the engine.
     */
    public static BGSCore getInstance() {
        return instance;
    }

    public TaskHelper getApi() {
        return this.taskHelper;
    }

    public EventBus getEventBus() {
        return eventBus;
    }

}