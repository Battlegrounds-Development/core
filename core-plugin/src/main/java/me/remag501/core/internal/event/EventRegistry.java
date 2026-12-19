package me.remag501.core.internal.event;

import org.bukkit.event.Event;
import org.bukkit.plugin.Plugin;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

public class EventRegistry {

    /** Accepts every subscribed event class. */
    public static final Predicate<Class<? extends Event>> ANY_CLASS = clazz -> true;

    // Structure: EventClass -> Map<UUID, Map<Namespace, Subscription>>
    private final Map<Class<? extends Event>, Map<UUID, Map<String, Subscription<?>>>> scopedRegistry = new ConcurrentHashMap<>();

    // Fallback for global listeners that don't belong to a player.
    // Copy-on-write: handlers may subscribe while an event is being dispatched (and chat events arrive async).
    private final Map<Class<? extends Event>, List<Subscription<?>>> globalRegistry = new ConcurrentHashMap<>();

    private final Logger logger;

    public EventRegistry(Logger logger) {
        this.logger = logger;
    }

    public <T extends Event> void register(Class<T> eventClass, Subscription<T> subscription) {
        UUID owner = subscription.getOwnerId();
        String namespace = subscription.getNamespace();

        if (owner == null) {
            globalRegistry.computeIfAbsent(eventClass, k -> new CopyOnWriteArrayList<>()).add(subscription);
            return;
        }

        // Tiered lookup: Event -> Player -> Namespace
        scopedRegistry.computeIfAbsent(eventClass, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(owner, k -> new ConcurrentHashMap<>())
                .put(namespace, subscription);
    }

    /**
     * The Master Post: Called by the Core's GlobalListener once per Bukkit event.
     * Runs every matching global subscription once, then the scoped subscriptions of each distinct owner.
     */
    public void post(Event event, UUID... owners) {
        post(event, ANY_CLASS, owners);
    }

    /**
     * Like {@link #post(Event, UUID...)}, but only runs subscriptions whose subscribed event class passes
     * {@code accept}. Used where one Bukkit event reaches several of the Core's handlers
     * (e.g. EntityDamageByEntityEvent also reaches the EntityDamageEvent handler), so each subscription
     * still runs exactly once.
     */
    public void post(Event event, Predicate<Class<? extends Event>> accept, UUID... owners) {
        // 1. Run Global Listeners (once, regardless of how many owners are involved)
        globalRegistry.forEach((clazz, subs) -> {
            if (clazz.isInstance(event) && accept.test(clazz)) {
                subs.forEach(sub -> execute(sub, event));
            }
        });

        // 2. Run Scoped Listeners, once per distinct owner (an entity can be both attacker and victim)
        Set<UUID> distinctOwners = new LinkedHashSet<>();
        for (UUID owner : owners) {
            if (owner != null) distinctOwners.add(owner);
        }
        if (distinctOwners.isEmpty()) return;

        scopedRegistry.forEach((clazz, eventMap) -> {
            if (!clazz.isInstance(event) || !accept.test(clazz)) return;
            for (UUID owner : distinctOwners) {
                Map<String, Subscription<?>> playerSubs = eventMap.get(owner);
                if (playerSubs != null) {
                    playerSubs.values().forEach(sub -> execute(sub, event));
                }
            }
        });
    }

    /** Runs one subscription so a failing handler can't stop the others (or the Bukkit event) from running. */
    private void execute(Subscription<?> sub, Event event) {
        try {
            sub.execute(event);
        } catch (RuntimeException | LinkageError e) {
            Plugin plugin = sub.getPlugin();
            logger.log(Level.SEVERE, "Event subscription '" + sub.getNamespace() + "'"
                    + (plugin != null ? " from " + plugin.getName() : "")
                    + " failed while handling " + event.getEventName(), e);
        }
    }

    public void unregister(UUID ownerId, String namespace) {
        scopedRegistry.values().forEach(playerMap ->
                // Drop the owner's map once it's empty so per-player entries don't pile up.
                playerMap.computeIfPresent(ownerId, (id, subs) -> {
                    subs.remove(namespace);
                    return subs.isEmpty() ? null : subs;
                }));
    }

    /** Removes every subscription whose handler belongs to {@code plugin} (called when that plugin disables). */
    public void unregisterPlugin(Plugin plugin) {
        Predicate<Subscription<?>> ownedByPlugin = sub -> Objects.equals(sub.getPlugin(), plugin);

        globalRegistry.values().forEach(subs -> subs.removeIf(ownedByPlugin));
        scopedRegistry.values().forEach(playerMap -> playerMap.values().removeIf(subs -> {
            subs.values().removeIf(ownedByPlugin);
            return subs.isEmpty();
        }));
    }
}
