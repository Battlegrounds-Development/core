package me.remag501.core.internal.update;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/** Bukkit events for the updater. Registered in {@code CorePlugin.onEnable}, like Core's other listeners. */
public class UpdateListener implements Listener {

    private final UpdateManager updateManager;

    public UpdateListener(UpdateManager updateManager) {
        this.updateManager = updateManager;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        updateManager.notifyOnJoin(event.getPlayer());
    }
}
