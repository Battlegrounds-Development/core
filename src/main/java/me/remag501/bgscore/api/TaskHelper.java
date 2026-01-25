package me.remag501.bgscore.api;

import me.remag501.bgscore.BGSCore;
import me.remag501.bgscore.bus.SubscriptionBuilder;
import me.remag501.bgscore.heartbeat.HeartbeatService;
import org.bukkit.Bukkit;
import org.bukkit.event.Event;

import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Service class to bridge external plugins to the BGS Core Heartbeat.
 * Access this via BGSCore#getTaskHelper().
 */
public class TaskHelper {

    private final HeartbeatService heartbeat;

    /**
     * Constructor used for Dependency Injection.
     * @param heartbeat The engine service this helper will feed tasks into.
     */
    public TaskHelper(HeartbeatService heartbeat) {
        this.heartbeat = heartbeat;
    }

    // --- HEARTBEAT / TASK METHODS ---

    /**
     * The primary task registration method.
     * * @param ownerId         The UUID of the player or object owning this task.
     * @param category        The unique identifier for this task type (e.g., "infernus-trail").
     * @param delay           How many ticks to wait before the first execution.
     * @param interval        Ticks between each subsequent execution.
     * @param allowDuplicates If true, appends a random suffix to the category to allow multiple instances.
     * If false, removes any existing task with the same ownerId and category.
     * @param logic           The task logic. Returns true to terminate the task, false to continue.
     */
    /**
     * The primary task registration method.
     */
    public void subscribe(UUID ownerId, String category, int delay, int interval, boolean allowDuplicates, Predicate<Integer> logic) {
        // Safety check for modulo logic
        int safeInterval = Math.max(1, interval);
        String taskName;

        if (allowDuplicates) {
            // Force-unique name
            taskName = category + "-" + UUID.randomUUID().toString().substring(0, 4);
        } else {
            // Enforce singleton category
            taskName = category;
            if (this.heartbeat.hasTask(ownerId, taskName)) {
                this.heartbeat.removeTask(ownerId, taskName);
            }
        }

        this.heartbeat.addTask(new KeyedTickable() {
            private int elapsed = 0;
            private final long startTick = Bukkit.getCurrentTick() + delay;

            @Override public UUID getOwnerId() { return ownerId; }
            @Override public String getTaskType() { return taskName; }

            @Override
            public boolean tick() {
                // Wait until the delayed start tick is reached
                if (Bukkit.getCurrentTick() < startTick) return false;

                // Execute logic based on the interval
                if (elapsed % safeInterval == 0) {
                    boolean shouldStop = logic.test(elapsed);
                    elapsed++;
                    return shouldStop;
                }

                elapsed++;
                return false;
            }
        });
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
        this.heartbeat.getRegistry().scheduleDelayed(delayTicks, logic);
    }

    // --- EVENT BUS METHODS ---

    /**
     * Initiates the fluently-styled registration of an event listener.
     * * @param eventClass The Bukkit Event class to listen for.
     * @param <T>        The event type.
     * @return A SubscriptionBuilder to define filters and handlers.
     */
    public <T extends Event> SubscriptionBuilder<T> subscribe(Class<T> eventClass) {
        Bukkit.getLogger().info("[BGSCore] #Core-Bus# Registering new sub for: " + eventClass.getSimpleName());
        return new SubscriptionBuilder<>(eventClass);
    }

    // --- Unregistration & Management ---

    /**
     * Surgically removes a specific event listener namespace for a player.
     */
    public void unregisterListener(UUID ownerId, String namespace) {
        BGSCore.getInstance().getEventBus().unregister(ownerId, namespace);
    }

    /**
     * Surgically removes a specific task namespace for a player.
     */
    public void stopTask(UUID ownerId, String namespace) {
        this.heartbeat.removeTask(ownerId, namespace);
    }

    /**
     * INTERNAL USE ONLY: Bypasses the helper logic to add a raw KeyedTickable.
     * Use with extreme caution to avoid key collisions.
     */
    public void addTracker(KeyedTickable tracker) {
        this.heartbeat.addTask(tracker);
    }

}