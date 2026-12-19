package me.remag501.core.internal.task;

import me.remag501.core.api.task.KeyedTickable;
import org.bukkit.Bukkit;

import java.util.UUID;
import java.util.function.Predicate;

/**
 * A task created through {@link TaskManager}. Keeps the category it was subscribed under separately
 * from its (possibly suffixed) task type, so lookups by category match exactly.
 */
final class ScheduledTask implements KeyedTickable {

    private final UUID ownerId;
    private final String category;
    private final String taskType;
    private final int interval;
    private final long startTick;
    private final Predicate<Integer> logic;
    private int elapsed = 0;

    ScheduledTask(UUID ownerId, String category, String taskType, int delay, int interval, Predicate<Integer> logic) {
        this.ownerId = ownerId;
        this.category = category;
        this.taskType = taskType;
        this.interval = Math.max(1, interval); // Safety check for modulo logic
        this.startTick = Bukkit.getCurrentTick() + delay;
        this.logic = logic;
    }

    @Override public UUID getOwnerId() { return ownerId; }
    @Override public String getTaskType() { return taskType; }

    /** The category passed to {@code subscribe}, without any duplicate suffix. */
    String getCategory() { return category; }

    /** The task logic; its class tells which plugin scheduled the task. */
    Object getLogic() { return logic; }

    @Override
    public boolean tick() {
        // Wait until the delayed start tick is reached
        if (Bukkit.getCurrentTick() < startTick) return false;

        // Execute logic based on the interval
        if (elapsed % interval == 0) {
            boolean shouldStop = logic.test(elapsed);
            elapsed++;
            return shouldStop;
        }

        elapsed++;
        return false;
    }
}
