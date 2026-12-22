package me.remag501.core.internal.task;

import me.remag501.core.api.task.KeyedTickable;
import me.remag501.core.api.task.TaskService;
import org.bukkit.Bukkit;

import java.nio.charset.StandardCharsets;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Service class to bridge external plugins to the BGS Core Heartbeat.
 * Access this via BGSCore#getTaskHelper().
 */
public class TaskManager implements TaskService {

    private final HeartbeatService heartbeat;
    private final TaskRegistry taskRegistry;

    /** Owner of Core's own heartbeat tasks. */
    public static final UUID CORE_OWNER = UUID.nameUUIDFromBytes("BGSCore".getBytes(StandardCharsets.UTF_8));
    private static final String MAIN_THREAD_HANDOFF = "main-thread-handoff";
    private static final Logger LOG = Logger.getLogger("BGSCore");

    /** Work handed back from {@link #async} threads, run by the heartbeat on the main thread. */
    private final Queue<Runnable> mainThreadQueue = new ConcurrentLinkedQueue<>();
    private ExecutorService asyncPool; // created on first use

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
        taskRegistry.scheduleDelayed(delayTicks, logic);
    }

    // --- OFF-MAIN-THREAD WORK ---

    /**
     * Runs {@code work} on one of Core's background threads, for slow I/O such as HTTP calls or
     * file downloads. Never call the Bukkit API from {@code work}: hand results back with
     * {@link #runOnMain(Runnable)}.
     */
    public void async(Runnable work) {
        ensureStarted().execute(() -> {
            try {
                work.run();
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Async task failed", e);
            }
        });
    }

    /** Runs {@code logic} on the main thread at the next heartbeat tick. Safe to call from any thread. */
    public void runOnMain(Runnable logic) {
        ensureStarted();
        mainThreadQueue.add(logic);
    }

    /** Creates the background threads and the heartbeat task that drains the main-thread queue. */
    private synchronized ExecutorService ensureStarted() {
        if (asyncPool == null) {
            AtomicInteger n = new AtomicInteger();
            asyncPool = Executors.newFixedThreadPool(2, r -> {
                Thread t = new Thread(r, "BGSCore-async-" + n.incrementAndGet());
                t.setDaemon(true);
                return t;
            });
            subscribe(CORE_OWNER, MAIN_THREAD_HANDOFF, 0, 1, ticks -> {
                drainMainThreadQueue();
                return false;
            });
        }
        return asyncPool;
    }

    private void drainMainThreadQueue() {
        Runnable next;
        while ((next = mainThreadQueue.poll()) != null) {
            try {
                next.run();
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Main-thread task failed", e);
            }
        }
    }

    /** Stops the background threads. Called from {@code CorePlugin.onDisable}. */
    public synchronized void shutdown() {
        if (asyncPool != null) {
            asyncPool.shutdownNow();
            asyncPool = null;
        }
        mainThreadQueue.clear();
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
        this.subscribe(
                tickable.getOwnerId(),
                tickable.getTaskType(),
                0, // delay
                1, // interval
                true, // allowDuplicates
                (ticks) -> tickable.tick()
        );
    }

}