package me.remag501.bgscore.registry;

import me.remag501.bgscore.api.KeyedTickable;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class TaskRegistry {

    // Using ConcurrentHashMap for thread-safety (industry standard)
    private final Map<UUID, KeyedTickable> activeTasks = new ConcurrentHashMap<>();

    public void register(KeyedTickable task) {
        activeTasks.put(task.getUniqueId(), task);
    }

    public void unregister(UUID id) {
        activeTasks.remove(id);
    }

    public Optional<KeyedTickable> getTask(UUID id) {
        return Optional.ofNullable(activeTasks.get(id));
    }

    public boolean isActive(UUID id) {
        return activeTasks.containsKey(id);
    }

    /**
     * Internal Core use: Clears the registry of tasks that finished themselves.
     */
    public void removeIfFinished(UUID id, boolean isFinished) {
        if (isFinished) {
            activeTasks.remove(id);
        }
    }
}