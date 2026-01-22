package me.remag501.bgscore.bus;

import me.remag501.bgscore.BGSCore;
import org.bukkit.event.Event;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class SubscriptionBuilder<T extends Event> {
    private final Class<T> eventClass;
    private final List<Predicate<T>> filters = new ArrayList<>();

    public SubscriptionBuilder(Class<T> eventClass) {
        this.eventClass = eventClass;
    }

    public SubscriptionBuilder<T> filter(Predicate<T> filter) {
        filters.add(filter);
        return this;
    }

    public void handler(Consumer<T> handler) {
        Subscription<T> sub = new Subscription<>(filters, handler);
        // Automatically register with the Core's EventBus
        BGSCore.getInstance().getEventBus().register(eventClass, sub);
    }
}