package me.remag501.core.internal.task;

import me.remag501.core.internal.ability.AbilityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskManagerAsyncTest {

    private ServerMock server;
    private TaskManager tasks;
    private Thread mainThread;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        TaskRegistry registry = new TaskRegistry();
        HeartbeatService heartbeat = new HeartbeatService(new AbilityManager(), registry);
        heartbeat.runTaskTimer(MockBukkit.createMockPlugin("BGSCore"), 0L, 1L);
        tasks = new TaskManager(heartbeat, registry);
        mainThread = Thread.currentThread();
    }

    @AfterEach
    void tearDown() {
        tasks.shutdown();
        MockBukkit.unmock();
    }

    @Test
    void asyncRunsOffTheMainThreadAndHandsBackOnTheNextTick() throws InterruptedException {
        AtomicReference<Thread> worker = new AtomicReference<>();
        AtomicReference<Thread> backOnMain = new AtomicReference<>();
        CountDownLatch queued = new CountDownLatch(1);

        tasks.async(() -> {
            worker.set(Thread.currentThread());
            tasks.runOnMain(() -> backOnMain.set(Thread.currentThread()));
            queued.countDown();
        });
        assertTrue(queued.await(5, TimeUnit.SECONDS));
        assertNotEquals(mainThread, worker.get());
        assertTrue(worker.get().getName().startsWith("BGSCore-async-"));
        assertNull(backOnMain.get(), "handed-back work waits for the heartbeat");

        server.getScheduler().performOneTick();
        assertEquals(mainThread, backOnMain.get());
    }

    @Test
    void aFailingAsyncTaskDoesNotStopLaterOnes() throws InterruptedException {
        CountDownLatch ran = new CountDownLatch(1);
        tasks.async(() -> {
            throw new IllegalStateException("boom");
        });
        tasks.async(ran::countDown);
        assertTrue(ran.await(5, TimeUnit.SECONDS));
    }

    @Test
    void shutdownDropsPendingMainThreadWork() {
        AtomicReference<String> ran = new AtomicReference<>();
        tasks.runOnMain(() -> ran.set("ran"));
        tasks.shutdown();
        server.getScheduler().performOneTick();
        assertNull(ran.get());
    }
}
