package me.remag501.bgscore.api.bus;

import me.remag501.bgscore.internal.bus.EventBus;
import me.remag501.bgscore.internal.bus.Subscription;
import org.bukkit.event.Event;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class SubscriptionBuilder<T extends Event> {

    private final EventBus eventBus;
    private final Class<T> eventClass;

    private final List<Predicate<T>> filters = new ArrayList<>();
    private UUID ownerId = null;
    private String namespace = "general";

    public SubscriptionBuilder(EventBus eventBus, Class<T> eventClass) {
        this.eventBus = eventBus;
        this.eventClass = eventClass;
    }

    public SubscriptionBuilder<T> owner(UUID ownerId) {
        this.ownerId = ownerId;
        return this;
    }

    public SubscriptionBuilder<T> namespace(String namespace) {
        this.namespace = namespace;
        return this;
    }

    public SubscriptionBuilder<T> filter(Predicate<T> filter) {
        filters.add(filter);
        return this;
    }

    public void handler(Consumer<T> handler) {
        Subscription<T> sub = new Subscription<>(filters, handler, ownerId, namespace);
        eventBus.register(eventClass, sub);
    }
}