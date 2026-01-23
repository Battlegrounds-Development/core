package me.remag501.bgscore.heartbeat;

import me.remag501.bgscore.api.KeyedTickable;
import me.remag501.bgscore.registry.TaskRegistry;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class HeartbeatService extends BukkitRunnable {

    private final TaskRegistry registry = new TaskRegistry();

    // Inside HeartbeatService.java
    @Override
    public void run() {
        long currentTick = Bukkit.getCurrentTick();

        // 1. Handle Delayed Tasks (Polled and cleared instantly)
        List<Runnable> toRun = registry.pollDelayedTasks(currentTick);
        if (toRun != null) {
            for (Runnable task : toRun) {
                try { task.run(); }
                catch (Exception e) { e.printStackTrace(); }
            }
        }

        // 2. Handle Ticking Tasks
        // We iterate directly on the values collection.
        // removeIf is safe for ConcurrentHashMap.values()!
        registry.getAllTasks().removeIf(task -> {
            try {
                return task.tick(); // If true, it's removed from activeTasks
            } catch (Exception e) {
                e.printStackTrace();
                return true; // Purge broken tasks
            }
        });
    }

    public void addTask(KeyedTickable task) {
        registry.register(task);
    }

    public TaskRegistry getRegistry() {
        return registry;
    }

    public boolean hasTask(UUID ownerId, String category) {
        return registry.hasTask(ownerId, category);
    }

    public void removeTask(UUID ownerId, String category) {
        registry.removeTask(ownerId, category);
    }



}