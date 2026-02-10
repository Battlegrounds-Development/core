package me.remag501.bgscore.api.namespace;

import org.bukkit.NamespacedKey;

public interface NamespaceService {
    // Globals
    NamespacedKey getPerkIdKey();
    NamespacedKey getRarityKey();
    NamespacedKey getArmorSetKey();
    NamespacedKey getDurabilityKey();
    NamespacedKey getMaxDurabilityKey();
    NamespacedKey getItemIdKey();
    NamespacedKey getMapVersionKey();

    // Dynamic
    NamespacedKey key(String key);
}