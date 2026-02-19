package me.remag501.bgscore.internal.task;

import me.remag501.bgscore.api.task.KeyedTickable;
import me.remag501.bgscore.internal.ability.AbilityManager;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.List;
import java.util.UUID;

public class HeartbeatService extends BukkitRunnable {

    private final TaskRegistry taskRegistry;
    private final AbilityManager abilityManager;

    public HeartbeatService(AbilityManager abilityManager, TaskRegistry taskRegistry) {
        this.abilityManager = abilityManager;
        this.taskRegistry = taskRegistry;
    }

    // Inside HeartbeatService.java
    @Override
    public void run() {
        long currentTick = Bukkit.getCurrentTick();

        // 1. Handle Delayed Tasks (Polled and cleared instantly)
        List<Runnable> toRun = taskRegistry.pollDelayedTasks(currentTick);
        if (toRun != null) {
            for (Runnable task : toRun) {
                try { task.run(); }
                catch (Exception e) { e.printStackTrace(); }
            }
        }

        // 2. Handle Ticking Tasks
        // We iterate directly on the values collection.
        // removeIf is safe for ConcurrentHashMap.values()!
        taskRegistry.getAllTasks().removeIf(task -> {
            try {
                return task.tick(); // If true, it's removed from activeTasks
            } catch (Exception e) {
                e.printStackTrace();
                return true; // Purge broken tasks
            }
        });

        // 3. Handle abilities
        try {
            abilityManager.onTick();
        } catch (Exception e) {
            Bukkit.getLogger().severe("Error in Ability Heartbeat: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void addTask(KeyedTickable task) {
        taskRegistry.register(task);
    }

    public boolean hasTask(UUID ownerId, String category) {
        return taskRegistry.hasTask(ownerId, category);
    }

    public void removeTask(UUID ownerId, String category) {
        taskRegistry.removeTask(ownerId, category);
    }



}