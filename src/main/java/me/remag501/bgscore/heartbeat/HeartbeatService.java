package me.remag501.bgscore.heartbeat;

import me.remag501.bgscore.api.Tickable;
import org.bukkit.scheduler.BukkitRunnable;
import java.util.ArrayList;
import java.util.List;

public class HeartbeatService extends BukkitRunnable {

    // Using a list to manage active ticking objects
    private final List<Tickable> tasks = new ArrayList<>();
    private final List<Tickable> toAdd = new ArrayList<>();

    public void addTask(Tickable task) {
        synchronized (toAdd) {
            toAdd.add(task);
        }
    }

    @Override
    public void run() {
        // 1. Add pending tasks (prevents ConcurrentModificationException)
        synchronized (toAdd) {
            if (!toAdd.isEmpty()) {
                tasks.addAll(toAdd);
                toAdd.clear();
            }
        }

        // 2. Execute and prune finished tasks
        tasks.removeIf(Tickable::tick);
    }
}