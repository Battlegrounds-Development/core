package me.remag501.bgscore.bus;

import org.bukkit.event.Event;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class EventBus {
    // Map an Event class to a list of subscriptions for that specific event
    private final Map<Class<? extends Event>, List<Subscription<?>>> registry = new ConcurrentHashMap<>();

    public <T extends Event> void register(Class<T> eventClass, Subscription<T> subscription) {
        registry.computeIfAbsent(eventClass, k -> new ArrayList<>()).add(subscription);
    }

    /**
     * This is called by the Core's GlobalListener.
     * It finds all subscriptions for the specific event type and runs them.
     */
    public void post(Event event) {
        List<Subscription<?>> subs = registry.get(event.getClass());
        if (subs == null || subs.isEmpty()) return;

        for (Subscription<?> sub : subs) {
            sub.execute(event);
        }
    }
}