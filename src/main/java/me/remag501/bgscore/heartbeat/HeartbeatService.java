package me.remag501.bgscore.heartbeat;

import me.remag501.bgscore.api.KeyedTickable;
import me.remag501.bgscore.registry.TaskRegistry;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class HeartbeatService extends BukkitRunnable {

    private final TaskRegistry registry = new TaskRegistry();

    @Override
    public void run() {
        long currentTick = Bukkit.getCurrentTick();

        // 1. Handle Delayed Tasks (runTaskLater style)
        List<Runnable> toRun = registry.pollDelayedTasks(currentTick);
        if (toRun != null) {
            for (Runnable task : toRun) {
                try {
                    task.run();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }

        // 2. Handle Ticking Tasks (Existing logic
        // Use an iterator or a copy of the collection to avoid ConcurrentModificationException
        for (KeyedTickable task : registry.getAllTasks()) {
            try {
                if (task.tick()) {
                    registry.unregister(task.getFullKey());
                }
            } catch (Exception e) {
                // If one task crashes, unregister it so it doesn't break the whole engine
                registry.unregister(task.getFullKey());
                e.printStackTrace();
            }
        }
    }

    public void addTask(KeyedTickable task) {
        registry.register(task);
    }

    public TaskRegistry getRegistry() {
        return registry;
    }
}