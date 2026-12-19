package me.remag501.core.api.event;

import org.bukkit.event.Event;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Fluent builder returned by {@link EventService#subscribe(Class)}.
 *
 * @param <T> event type
 */
public class SubscriptionBuilder<T extends Event> {

    /**
     * Everything needed to register a subscription; handed to the core implementation.
     *
     * @param eventClass event type
     * @param filters    predicates that must all pass before the handler runs
     * @param handler    event handler
     * @param ownerId    owning player/entity id, or {@code null}
     * @param namespace  grouping key used by {@link EventService#unregisterListener(UUID, String)}
     * @param <T>        event type
     */
    public record Spec<T extends Event>(Class<T> eventClass, List<Predicate<T>> filters,
                                        Consumer<T> handler, UUID ownerId, String namespace) {
    }

    private final Class<T> eventClass;
    private final Consumer<Spec<T>> registrar;

    private final List<Predicate<T>> filters = new ArrayList<>();
    private UUID ownerId = null;
    private String namespace = "general";

    /**
     * Created by the core implementation; plugins obtain builders via {@link EventService#subscribe(Class)}.
     *
     * @param eventClass event type
     * @param registrar  receives the finished subscription when {@link #handler(Consumer)} is called
     */
    public SubscriptionBuilder(Class<T> eventClass, Consumer<Spec<T>> registrar) {
        this.eventClass = eventClass;
        this.registrar = registrar;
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
        registrar.accept(new Spec<>(eventClass, filters, handler, ownerId, namespace));
    }
}
