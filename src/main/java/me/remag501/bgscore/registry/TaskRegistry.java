package me.remag501.bgscore.registry;

import me.remag501.bgscore.api.KeyedTickable;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class TaskRegistry {

    // Storage using the composite String key: "UUID:Type-Random"
    private final Map<String, KeyedTickable> activeTasks = new ConcurrentHashMap<>();

    public void register(KeyedTickable task) {
        activeTasks.put(task.getFullKey(), task);
    }

    public void unregister(String fullKey) {
        activeTasks.remove(fullKey);
    }

    /**
     * "The Purge": Removes ALL tasks associated with a specific owner.
     * Essential for PlayerQuitEvent or EntityDeathEvent.
     */
    public void unregisterAll(UUID ownerId) {
        String prefix = ownerId.toString();
        activeTasks.keySet().removeIf(key -> key.startsWith(prefix));
    }

    /**
     * Provides the engine with the list of tasks to process.
     */
    public Collection<KeyedTickable> getAllTasks() {
        return activeTasks.values();
    }

    public int getTaskCount() {
        return activeTasks.size();
    }
}