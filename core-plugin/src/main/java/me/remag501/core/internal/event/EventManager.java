package me.remag501.core.internal.event;

import me.remag501.core.api.event.EventService;
import me.remag501.core.api.event.SubscriptionBuilder;
import org.bukkit.Bukkit;
import org.bukkit.event.Event;

import java.util.UUID;

public class EventManager implements EventService {

    private final EventRegistry eventRegistry;

    public EventManager(EventRegistry eventRegistry) {
        this.eventRegistry = eventRegistry;
    }

    // --- EVENT BUS METHODS ---

    /**
     * Initiates the fluently-styled registration of an event listener.
     * * @param eventClass The Bukkit Event class to listen for.
     * @param <T>        The event type.
     * @return A SubscriptionBuilder to define filters and handlers.
     */
    public <T extends Event> SubscriptionBuilder<T> subscribe(Class<T> eventClass) {
        Bukkit.getLogger().fine("[BGSCore] #Core-Bus# Registering new sub for: " + eventClass.getSimpleName());
        return new SubscriptionBuilder<>(eventClass, spec -> eventRegistry.register(spec.eventClass(),
                new Subscription<>(spec.filters(), spec.handler(), spec.ownerId(), spec.namespace())));
    }

    // --- Unregistration & Management ---

    /**
     * Surgically removes a specific event listener namespace for a player.
     */
    public void unregisterListener(UUID ownerId, String namespace) {
        eventRegistry.unregister(ownerId, namespace);
    }
}
