package me.remag501.bgscore.internal.task;

/**
 * Represents a logic unit that needs to run every server tick.
 */
public interface Tickable {
    /**
     * Executes the logic for one tick.
     * @return true if the task is complete and should be removed from the engine.
     * false if it should continue ticking.
     */
    boolean tick();
}