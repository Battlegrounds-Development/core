package me.remag501.core.internal.task;

import org.bukkit.Bukkit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskRegistryTest {

    private TaskRegistry registry;

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
        registry = new TaskRegistry();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void delayedTaskRunsOnItsTick() {
        long now = Bukkit.getCurrentTick();
        Runnable task = () -> { };
        registry.scheduleDelayed(2, task);

        assertTrue(registry.pollDelayedTasks(now + 1).isEmpty());
        assertEquals(List.of(task), registry.pollDelayedTasks(now + 2));
        assertTrue(registry.pollDelayedTasks(now + 3).isEmpty());
    }

    @Test
    void overdueDelayedTaskIsNotLost() {
        long now = Bukkit.getCurrentTick();
        registry.pollDelayedTasks(now); // this tick's heartbeat already ran

        Runnable task = () -> { };
        registry.scheduleDelayed(0, task); // e.g. scheduled from an event handler later in the tick

        assertEquals(List.of(task), registry.pollDelayedTasks(now + 1));
    }

    @Test
    void overdueTasksRunInTickOrder() {
        long now = Bukkit.getCurrentTick();
        Runnable later = () -> { };
        Runnable sooner = () -> { };
        registry.scheduleDelayed(3, later);
        registry.scheduleDelayed(1, sooner);

        assertEquals(List.of(sooner, later), registry.pollDelayedTasks(now + 5));
    }
}
