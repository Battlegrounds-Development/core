package me.remag501.bgscore;

import me.remag501.bgscore.heartbeat.HeartbeatService;
import org.bukkit.plugin.java.JavaPlugin;

public class BGSCore extends JavaPlugin {

    private static BGSCore instance;
    private HeartbeatService heartbeatService;

    @Override
    public void onEnable() {
        instance = this;

        // Initialize and start the engine
        this.heartbeatService = new HeartbeatService();
        this.heartbeatService.runTaskTimer(this, 1L, 1L);

        getLogger().info("=================================");
        getLogger().info("   BGS Core Engine: ONLINE       ");
        getLogger().info("   Heartbeat: 20 ticks/sec       ");
        getLogger().info("=================================");
    }

    @Override
    public void onDisable() {
        // Safe cleanup: Clear all tasks on shutdown
        if (heartbeatService != null) {
            heartbeatService.getRegistry().getAllTasks().clear();
        }
        getLogger().info("BGS Core Engine: SHUTDOWN");
    }

    /**
     * The gateway for other plugins to access the engine.
     */
    public static BGSCore getInstance() {
        return instance;
    }

    public HeartbeatService getHeartbeat() {
        return heartbeatService;
    }
}