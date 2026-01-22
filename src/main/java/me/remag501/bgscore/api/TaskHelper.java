package me.remag501.bgscore.api;

import me.remag501.bgscore.bus.SubscriptionBuilder;
import me.remag501.bgscore.heartbeat.HeartbeatService;
import org.bukkit.Bukkit;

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

    /**
     * The Master Method.
     * @param delay How many ticks to wait before starting.
     * @param interval Ticks between each execution.
     */
    public void subscribe(UUID ownerId, String category, int delay, int interval, Predicate<Integer> logic) {
        String uniqueTaskName = category + "-" + UUID.randomUUID().toString().substring(0, 4);
        long startTick = Bukkit.getCurrentTick() + delay;

        this.heartbeat.addTask(new KeyedTickable() {
            private int elapsed = 0;

            @Override
            public UUID getOwnerId() { return ownerId; }

            @Override
            public String getTaskType() { return uniqueTaskName; }

            @Override
            public boolean tick() {
                // If the server hasn't reached our start time yet, just wait
                if (Bukkit.getCurrentTick() < startTick) {
                    return false;
                }

                // Logic for the interval
                if (elapsed % interval == 0) {
                    boolean shouldStop = logic.test(elapsed);
                    elapsed++;
                    return shouldStop;
                }

                elapsed++;
                return false;
            }
        });
    }

    /* --- Common Overloads --- */

    public <T extends org.bukkit.event.Event> SubscriptionBuilder<T> subscribe(Class<T> eventClass) {
        Bukkit.getLogger().info("[BGSCore] #Core-Bus# Registering new sub for: " + eventClass.getSimpleName());
        return new SubscriptionBuilder<>(eventClass);
    }



    public void subscribe(UUID id, int delay, int interval, Predicate<Integer> logic) {
        subscribe(id, "general", delay, interval, logic);
    }

    public void subscribe(UUID id, int interval, Predicate<Integer> logic) {
        subscribe(id, 0, interval, logic);
    }

    public void subscribe(UUID id, Predicate<Integer> logic) {
        subscribe(id, "general", 0, 1, logic);
    }

    /**
     * Runs once after a delay.
     */
    public void delay(int delayTicks, Runnable logic) {
        this.heartbeat.getRegistry().scheduleDelayed(delayTicks, logic);
    }

    /**
     * INTERNAL USE ONLY: Bypasses the helper logic to add a raw KeyedTickable.
     * Use with extreme caution to avoid key collisions.
     */
    public void addTracker(KeyedTickable tracker) {
        this.heartbeat.addTask(tracker);
    }
}