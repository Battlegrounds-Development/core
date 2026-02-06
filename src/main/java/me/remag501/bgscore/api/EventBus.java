package me.remag501.bgscore.api;

import me.remag501.bgscore.bus.Subscription;
import org.bukkit.event.Event;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class EventBus {
    // Structure: EventClass -> Map<UUID, Map<Namespace, Subscription>>
    private final Map<Class<? extends Event>, Map<UUID, Map<String, Subscription<?>>>> scopedRegistry = new ConcurrentHashMap<>();

    // Fallback for global listeners that don't belong to a player
    private final Map<Class<? extends Event>, List<Subscription<?>>> globalRegistry = new ConcurrentHashMap<>();

    public <T extends Event> void register(Class<T> eventClass, Subscription<T> subscription) {
        UUID owner = subscription.getOwnerId();
        String namespace = subscription.getNamespace();

        if (owner == null) {
            globalRegistry.computeIfAbsent(eventClass, k -> new ArrayList<>()).add(subscription);
            return;
        }

        // Tiered lookup: Event -> Player -> Namespace
        scopedRegistry.computeIfAbsent(eventClass, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(owner, k -> new ConcurrentHashMap<>())
                .put(namespace, subscription);
    }

    /**
     * The Master Post: Called by the Core's GlobalListener.
     */
    public void post(Event event, UUID playerUuid) {
        // 1. Run Global Listeners
        globalRegistry.forEach((clazz, subs) -> {
            if (clazz.isInstance(event)) {
                subs.forEach(sub -> sub.execute(event));
            }
        });

        // 2. Run Scoped Listeners
        if (playerUuid == null) return;

        scopedRegistry.forEach((clazz, eventMap) -> {
            if (clazz.isInstance(event)) {
                Map<String, Subscription<?>> playerSubs = eventMap.get(playerUuid);
                if (playerSubs != null) {
                    playerSubs.values().forEach(sub -> sub.execute(event));
                }
            }
        });
    }

    public void unregister(UUID ownerId, String namespace) {
        scopedRegistry.values().forEach(playerMap -> {
            Map<String, Subscription<?>> subs = playerMap.get(ownerId);
            if (subs != null) subs.remove(namespace);
        });
    }
}