package me.remag501.bgscore;

import me.remag501.bgscore.heartbeat.HeartbeatService;
import org.bukkit.plugin.java.JavaPlugin;

public class BGSCore extends JavaPlugin {

    private static BGSCore instance;
    private HeartbeatService heartbeatService;

    @Override
    public void onEnable() {
        instance = this;

        // Initialize the Heartbeat
        this.heartbeatService = new HeartbeatService();
        this.heartbeatService.runTaskTimer(this, 1L, 1L);

        getLogger().info("BGS Core Engine is now beating.");
    }

    public static BGSCore getInstance() {
        return instance;
    }

    public HeartbeatService getHeartbeat() {
        return heartbeatService;
    }
}