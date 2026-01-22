package me.remag501.bgscore.bus;

import org.bukkit.event.Event;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class Subscription<T extends Event> {
    private final List<Predicate<T>> filters;
    private final Consumer<T> handler;

    public Subscription(List<Predicate<T>> filters, Consumer<T> handler) {
        this.filters = filters;
        this.handler = handler;
    }

    @SuppressWarnings("unchecked")
    public void execute(Event event) {
        T castedEvent = (T) event;
        // The Performance Leap: Short-circuiting filters
        for (Predicate<T> filter : filters) {
            if (!filter.test(castedEvent)) return;
        }
        handler.accept(castedEvent);
    }
}