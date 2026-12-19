package me.remag501.core.internal.task;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import me.remag501.core.internal.ability.AbilityManager;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

    @Test
    void stopTaskMatchesCategoryExactly() {
        UUID owner = UUID.randomUUID();
        TaskManager tasks = new TaskManager(new HeartbeatService(new AbilityManager(), registry), registry);
        tasks.subscribe(owner, "iceman_ult_dmg", 0, 1, t -> false);
        tasks.subscribe(owner, "iceman_ult", 0, 1, t -> false); // singleton: replaces only "iceman_ult"

        assertEquals(2, registry.getTaskCount());

        tasks.stopTask(owner, "iceman_ult");

        assertEquals(1, registry.getTaskCount());
        assertTrue(registry.hasTask(owner, "iceman_ult_dmg"));
        assertFalse(registry.hasTask(owner, "iceman_ult"));
    }

    @Test
    void stopTaskRemovesAllDuplicatesOfACategory() {
        UUID owner = UUID.randomUUID();
        TaskManager tasks = new TaskManager(new HeartbeatService(new AbilityManager(), registry), registry);
        tasks.subscribe(owner, "particle", 0, 1, true, t -> false);
        tasks.subscribe(owner, "particle", 0, 1, true, t -> false);
        tasks.subscribe(owner, "particles", 0, 1, true, t -> false);

        tasks.stopTask(owner, "particle");

        assertEquals(1, registry.getTaskCount());
        assertTrue(registry.hasTask(owner, "particles"));
    }

    @Test
    void stopTaskLeavesOtherOwnersAlone() {
        UUID owner = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        TaskManager tasks = new TaskManager(new HeartbeatService(new AbilityManager(), registry), registry);
        tasks.subscribe(owner, "general", 0, 1, t -> false);
        tasks.subscribe(other, "general", 0, 1, t -> false);

        tasks.stopTask(owner, "general");

        assertTrue(registry.hasTask(other, "general"));
    }

    @Test
    void disablingAPluginCancelsOnlyItsTasks() {
        Plugin other = MockBukkit.createMockPlugin("Other");
        Plugin disabled = MockBukkit.createMockPlugin("Disabled");
        Bukkit.getPluginManager().registerEvents(new TaskCleanupListener(registry), other);
        UUID owner = UUID.randomUUID();
        registry.register(new ScheduledTask(owner, "kept", "kept", 0, 1, t -> false, other));
        registry.register(new ScheduledTask(owner, "gone", "gone", 0, 1, t -> false, disabled));
        Runnable keptDelayed = () -> { };
        registry.scheduleDelayed(1, keptDelayed, other);
        registry.scheduleDelayed(1, () -> { }, disabled);

        Bukkit.getPluginManager().disablePlugin(disabled);

        assertTrue(registry.hasTask(owner, "kept"));
        assertFalse(registry.hasTask(owner, "gone"));
        assertEquals(List.of(keptDelayed), registry.pollDelayedTasks(Bukkit.getCurrentTick() + 1));
    }
}

