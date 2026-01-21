package me.remag501.bgscore.api;

import java.util.UUID;

public interface KeyedTickable extends Tickable {
    /**
     * @return The unique identifier for this task (e.g., the Item Entity UUID).
     */
    UUID getUniqueId();
    boolean tick();
}