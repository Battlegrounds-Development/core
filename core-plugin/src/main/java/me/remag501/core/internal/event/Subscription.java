package me.remag501.core.internal.event;

import org.bukkit.event.Event;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class Subscription<T extends Event> {
    private final List<Predicate<T>> filters;
    private final Consumer<T> handler;
    private final UUID ownerId;
    private final String namespace;
    private final Plugin plugin; // Plugin that registered the handler, or null if unknown

    public Subscription(List<Predicate<T>> filters, Consumer<T> handler, UUID ownerId, String namespace) {
        this(filters, handler, ownerId, namespace, providingPlugin(handler));
    }

    Subscription(List<Predicate<T>> filters, Consumer<T> handler, UUID ownerId, String namespace, Plugin plugin) {
        this.filters = filters;
        this.handler = handler;
        this.ownerId = ownerId;
        this.namespace = namespace;
        this.plugin = plugin;
    }

    public UUID getOwnerId() { return ownerId; }
    public String getNamespace() { return namespace; }
    public Plugin getPlugin() { return plugin; }

    @SuppressWarnings("unchecked")
    public void execute(Event event) {
        T castedEvent = (T) event;
        for (Predicate<T> filter : filters) {
            if (!filter.test(castedEvent)) return;
        }
        handler.accept(castedEvent);
    }

    /** The plugin whose class loader defined {@code handler} (lambdas included), or null outside a plugin. */
    private static Plugin providingPlugin(Object handler) {
        try {
            return JavaPlugin.getProvidingPlugin(handler.getClass());
        } catch (RuntimeException e) {
            return null;
        }
    }
}
