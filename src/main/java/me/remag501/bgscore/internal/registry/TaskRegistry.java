package me.remag501.bgscore.internal.registry;

import me.remag501.bgscore.internal.tick.KeyedTickable;
import org.bukkit.Bukkit;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class TaskRegistry {

    // Storage using the composite String key: "UUID:Type-Random"
    private final Map<String, KeyedTickable> activeTasks = new ConcurrentHashMap<>();
    private final Map<Long, List<Runnable>> delayedTasks = new ConcurrentHashMap<>();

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

    public void scheduleDelayed(int delayTicks, Runnable logic) {
        // Current Tick + Delay = Target Tick
        long targetTick = Bukkit.getCurrentTick() + delayTicks;

        delayedTasks.computeIfAbsent(targetTick, k -> new ArrayList<>()).add(logic);
    }

    public List<Runnable> pollDelayedTasks(long currentTick) {
        // If we have tasks for this exact tick, grab them and remove from map
        return delayedTasks.remove(currentTick);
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

    /**
     * Checks if an owner already has a task of a specific category active.
     */
    public boolean hasTask(UUID ownerId, String category) {
        String prefix = ownerId.toString() + ":" + category;
        return activeTasks.keySet().stream().anyMatch(key -> key.startsWith(prefix));
    }

    /**
     * Removes a specific category of task for an owner.
     */
    public void removeTask(UUID ownerId, String category) {
        String prefix = ownerId.toString() + ":" + category;
        activeTasks.keySet().removeIf(key -> key.startsWith(prefix));
    }

}