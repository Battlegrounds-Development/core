package me.remag501.bgscore.internal.event;

import org.bukkit.event.Event;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class Subscription<T extends Event> {
    private final List<Predicate<T>> filters;
    private final Consumer<T> handler;
    private final UUID ownerId;    // Added
    private final String namespace; // Added

    public Subscription(List<Predicate<T>> filters, Consumer<T> handler, UUID ownerId, String namespace) {
        this.filters = filters;
        this.handler = handler;
        this.ownerId = ownerId;
        this.namespace = namespace;
    }

    public UUID getOwnerId() { return ownerId; }
    public String getNamespace() { return namespace; }

    @SuppressWarnings("unchecked")
    public void execute(Event event) {
        T castedEvent = (T) event;
        for (Predicate<T> filter : filters) {
            if (!filter.test(castedEvent)) return;
        }
        handler.accept(castedEvent);
    }
}