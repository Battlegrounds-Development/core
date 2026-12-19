package me.remag501.core.internal.task;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;

/** Cancels a plugin's heartbeat tasks when it disables, so the Core never runs code from an unloaded plugin. */
public class TaskCleanupListener implements Listener {

    private final TaskRegistry taskRegistry;

    public TaskCleanupListener(TaskRegistry taskRegistry) {
        this.taskRegistry = taskRegistry;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPluginDisable(PluginDisableEvent event) {
        taskRegistry.unregisterPlugin(event.getPlugin());
    }
}
