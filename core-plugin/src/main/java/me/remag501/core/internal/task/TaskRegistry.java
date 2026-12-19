package me.remag501.core.internal.task;

import me.remag501.core.api.task.KeyedTickable;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ConcurrentNavigableMap;
import java.util.concurrent.ConcurrentSkipListMap;

public class TaskRegistry {

    // Storage using the composite String key: "UUID:Type-Random"
    private final Map<String, KeyedTickable> activeTasks = new ConcurrentHashMap<>();
    // Target tick -> tasks, sorted so every overdue tick can be drained at once
    private final ConcurrentNavigableMap<Long, Queue<DelayedTask>> delayedTasks = new ConcurrentSkipListMap<>();

    private record DelayedTask(Runnable logic, Plugin plugin) { }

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
        activeTasks.values().removeIf(task -> ownerId.equals(task.getOwnerId()));
    }

    public void scheduleDelayed(int delayTicks, Runnable logic) {
        scheduleDelayed(delayTicks, logic, providingPlugin(logic));
    }

    void scheduleDelayed(int delayTicks, Runnable logic, Plugin plugin) {
        // Current Tick + Delay = Target Tick
        long targetTick = Bukkit.getCurrentTick() + (long) delayTicks;

        delayedTasks.computeIfAbsent(targetTick, k -> new ConcurrentLinkedQueue<>()).add(new DelayedTask(logic, plugin));
    }

    /**
     * Removes and returns every delayed task due at or before {@code currentTick}, in tick order.
     * Includes overdue ticks, e.g. a delay of 0 scheduled after this tick's heartbeat already ran.
     */
    public List<Runnable> pollDelayedTasks(long currentTick) {
        List<Runnable> due = new ArrayList<>();
        Map.Entry<Long, Queue<DelayedTask>> entry;
        while ((entry = delayedTasks.firstEntry()) != null && entry.getKey() <= currentTick) {
            if (delayedTasks.remove(entry.getKey(), entry.getValue())) {
                entry.getValue().forEach(task -> due.add(task.logic()));
            }
        }
        return due;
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
        return activeTasks.values().stream().anyMatch(task -> matches(task, ownerId, category));
    }

    /**
     * Removes a specific category of task for an owner (including its duplicates).
     */
    public void removeTask(UUID ownerId, String category) {
        activeTasks.values().removeIf(task -> matches(task, ownerId, category));
    }

    /** Exact category match: "iceman_ult" must not match "iceman_ult_dmg". */
    private static boolean matches(KeyedTickable task, UUID ownerId, String category) {
        if (!ownerId.equals(task.getOwnerId())) return false;
        String taskCategory = task instanceof ScheduledTask scheduled ? scheduled.getCategory() : task.getTaskType();
        return category.equals(taskCategory);
    }

    /** Cancels every task and delayed task scheduled by {@code plugin} (called when that plugin disables). */
    public void unregisterPlugin(Plugin plugin) {
        activeTasks.values().removeIf(task ->
                task instanceof ScheduledTask scheduled && Objects.equals(scheduled.getPlugin(), plugin));
        delayedTasks.values().forEach(queue -> queue.removeIf(task -> Objects.equals(task.plugin(), plugin)));
    }

    /** The plugin whose class loader defined {@code source}'s class (lambdas included), or null outside a plugin. */
    static Plugin providingPlugin(Object source) {
        try {
            return JavaPlugin.getProvidingPlugin(source.getClass());
        } catch (RuntimeException e) {
            return null;
        }
    }
}
