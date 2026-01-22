package me.remag501.bgscore.api;

import me.remag501.bgscore.BGSCore;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Utility class to bridge external plugins to the BGS Core Heartbeat.
 */
public class TaskHelper {

    /**
     * The Master Subscribe method.
     * All other overloads call this to ensure uniqueness.
     */
    public static void subscribe(UUID ownerId, String category, int interval, Predicate<Integer> logic) {
        // Generate a sub-id to prevent key collisions for the same owner/category
        String uniqueTaskName = category + "-" + UUID.randomUUID().toString().substring(0, 4);

        BGSCore.getInstance().getHeartbeat().addTask(new KeyedTickable() {
            private int elapsed = 0;

            @Override
            public UUID getOwnerId() { return ownerId; }

            @Override
            public String getTaskType() { return uniqueTaskName; }

            @Override
            public boolean tick() {
                // If it's an interval tick (e.g. tick 0, 20, 40)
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

    /* --- Overloads for ease of use --- */

    /**
     * Interval subscription with a kill-switch (Predicate).
     * Uses a "general" category.
     */
    public static void subscribe(UUID id, int interval, Predicate<Integer> logic) {
        subscribe(id, "general", interval, logic);
    }

    /**
     * Interval subscription that runs indefinitely (Consumer).
     * Uses a "general" category.
     */
    public static void subscribe(UUID id, int interval, Consumer<Integer> logic) {
        subscribe(id, "general", interval, (elapsed) -> {
            logic.accept(elapsed);
            return false; // Never stops on its own
        });
    }

    /**
     * Standard 1-tick frequency subscription.
     */
    public static void subscribe(UUID id, Predicate<Integer> logic) {
        subscribe(id, "general", 1, logic);
    }

    public static void delay(int delayTicks, Runnable logic) {
        BGSCore.getInstance().getHeartbeat().getRegistry().scheduleDelayed(delayTicks, logic);
    }

    /**
     * Warning dangerous to use
     */
    public static void addTracker(KeyedTickable tracker) {
        BGSCore.getInstance().getHeartbeat().addTask(tracker);
    }

}