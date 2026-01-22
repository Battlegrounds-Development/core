package me.remag501.bgscore;

import me.remag501.bgscore.api.TaskHelper;
import me.remag501.bgscore.heartbeat.HeartbeatService;
import org.bukkit.plugin.java.JavaPlugin;

public class BGSCore extends JavaPlugin {

    private HeartbeatService heartbeat;
    private TaskHelper taskHelper;

    @Override
    public void onEnable() {
        // 1. Start the engine
        this.heartbeat = new HeartbeatService();
        this.heartbeat.runTaskTimer(this, 0L, 1L);

        // 2. Instantiate the helper with the engine
        this.taskHelper = new TaskHelper(this.heartbeat);

        getLogger().info("=================================");
        getLogger().info("   BGS Core Engine: ONLINE       ");
        getLogger().info("   Heartbeat: 20 ticks/sec       ");
        getLogger().info("=================================");
    }

    public TaskHelper getTaskHelper() {
        return this.taskHelper;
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
//    public static BGSCore getInstance() {
//        return instance;
//    }
}