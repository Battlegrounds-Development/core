package me.remag501.bgscore.heartbeat;

import me.remag501.bgscore.api.KeyedTickable;
import org.bukkit.scheduler.BukkitRunnable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class HeartbeatService extends BukkitRunnable {

    // Map-backed storage: Key is the Task UUID, Value is the logic object
    private final Map<java.util.UUID, KeyedTickable> activeTasks = new ConcurrentHashMap<>();

    /**
     * Registers a new task into the engine.
     * ConcurrentHashMap handles the thread-safety so we don't need 'synchronized' blocks.
     */
    public void addTask(KeyedTickable task) {
        activeTasks.put(task.getUniqueId(), task);
    }

    /**
     * Allows other plugins to manually stop a task (e.g., defusing a bomb).
     */
    public void removeTask(java.util.UUID uuid) {
        activeTasks.remove(uuid);
    }

    @Override
    public void run() {
        if (activeTasks.isEmpty()) return;

        // Using an Iterator or removeIf on entrySet is the standard way
        // to tick and prune in one pass.
        activeTasks.entrySet().removeIf(entry -> {
            try {
                // If tick() returns true, the task is finished and removed from the map
                return entry.getValue().tick();
            } catch (Exception e) {
                // Industry standard: Catch exceptions so one bad item
                // doesn't crash the entire Heartbeat/Server.
                e.printStackTrace();
                return true; // Remove the "broken" task
            }
        });
    }

    /**
     * Useful for debugging or API access.
     */
    public Map<java.util.UUID, KeyedTickable> getActiveTasks() {
        return activeTasks;
    }
}