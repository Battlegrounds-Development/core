package me.remag501.core.internal.task;

import me.remag501.core.api.task.KeyedTickable;
import me.remag501.core.api.task.TaskService;

import java.util.UUID;
import java.util.function.Predicate;

/**
 * Service class to bridge external plugins to the BGS Core Heartbeat.
 * Access this via BGSCore#getTaskHelper().
 */
public class TaskManager implements TaskService {

    private final HeartbeatService heartbeat;
    private final TaskRegistry taskRegistry;

    /**
     * Constructor used for Dependency Injection.
     * @param heartbeat The engine service this helper will feed tasks into.
     */
    public TaskManager(HeartbeatService heartbeat, TaskRegistry taskRegistry) {
        this.heartbeat = heartbeat;
        this.taskRegistry = taskRegistry;
    }

    // --- HEARTBEAT / TASK METHODS ---

    /**
     * The primary task registration method.
     *
     * @param ownerId         The UUID of the player or object owning this task.
     * @param category        The unique identifier for this task type (e.g., "infernus-trail").
     * @param delay           How many ticks to wait before the first execution.
     * @param interval        Ticks between each subsequent execution.
     * @param allowDuplicates If true, appends a random suffix to the category to allow multiple instances.
     * If false, removes any existing task with the same ownerId and category.
     * @param logic           The task logic. Returns true to terminate the task, false to continue.
     */
    public void subscribe(UUID ownerId, String category, int delay, int interval, boolean allowDuplicates, Predicate<Integer> logic) {
        schedule(ownerId, category, delay, interval, allowDuplicates, logic, logic);
    }

    /**
     * @param source the plugin-supplied object ({@code logic} or a {@link KeyedTickable}); its class
     *               loader identifies the plugin whose disable should cancel this task.
     */
    private void schedule(UUID ownerId, String category, int delay, int interval, boolean allowDuplicates,
                          Predicate<Integer> logic, Object source) {
        String taskName;

        if (allowDuplicates) {
            // Force-unique name
            taskName = category + "-" + UUID.randomUUID();
        } else {
            // Enforce singleton category
            taskName = category;
            if (this.heartbeat.hasTask(ownerId, taskName)) {
                this.heartbeat.removeTask(ownerId, taskName);
            }
        }

        this.heartbeat.addTask(new ScheduledTask(ownerId, category, taskName, delay, interval, logic,
                TaskRegistry.providingPlugin(source)));
    }

    /**
     * Overload for {@link #subscribe(UUID, String, int, int, boolean, Predicate)} that defaults
     * allowDuplicates to false.
     */
    public void subscribe(UUID ownerId, String category, int delay, int interval, Predicate<Integer> logic) {
        subscribe(ownerId, category, delay, interval, false, logic);
    }

    /**
     * Convenience overload for general tasks without a specific category name.
     */
    public void subscribe(UUID id, int delay, int interval, Predicate<Integer> logic) {
        subscribe(id, "general", delay, interval, logic);
    }

    /**
     * Convenience overload for tasks starting immediately.
     */
    public void subscribe(UUID id, int interval, Predicate<Integer> logic) {
        subscribe(id, 0, interval, logic);
    }

    /**
     * Convenience overload for tasks running every tick starting immediately.
     */
    public void subscribe(UUID id, Predicate<Integer> logic) {
        subscribe(id, "general", 0, 1, logic);
    }

    /**
     * Schedules a simple one-time task to run after a specific delay.
     * * @param delayTicks Ticks to wait before execution.
     * @param logic      The code to run.
     */
    public void delay(int delayTicks, Runnable logic) {
        taskRegistry.scheduleDelayed(delayTicks, logic);
    }

    /**
     * Surgically removes a specific task namespace for a player.
     */
    public void stopTask(UUID ownerId, String namespace) {
        this.heartbeat.removeTask(ownerId, namespace);
    }

    // Add this back to your TaskService implementation
    @Override
    public void subscribe(KeyedTickable tickable) {
        // We just wrap the object into our existing primitive-based method
        this.schedule(
                tickable.getOwnerId(),
                tickable.getTaskType(),
                0, // delay
                1, // interval
                true, // allowDuplicates
                (ticks) -> tickable.tick(),
                tickable
        );
    }

}