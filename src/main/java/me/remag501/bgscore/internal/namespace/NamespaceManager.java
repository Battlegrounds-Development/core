package me.remag501.bgscore.internal.namespace;

import me.remag501.bgscore.api.namespace.NamespaceService;
import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class NamespaceManager implements NamespaceService {

    private final String root = "bgs";
    private final Map<String, NamespacedKey> cache = new ConcurrentHashMap<>();

    private final NamespacedKey perkId, rarity, armorSet, durability, maxDurability, itemId, mapVersion;

    public NamespaceManager() {
        this.perkId = new NamespacedKey(root, "perk_id");
        this.rarity = new NamespacedKey(root, "rarity");
        this.armorSet = new NamespacedKey(root, "armor_set");
        this.durability = new NamespacedKey(root, "durability");
        this.maxDurability = new NamespacedKey(root, "max_durability");
        this.itemId = new NamespacedKey(root, "item_id");
        this.mapVersion = new NamespacedKey(root, "map_version");
    }

    @Override public NamespacedKey getPerkIdKey() { return perkId; }
    @Override public NamespacedKey getRarityKey() { return rarity; }
    @Override public NamespacedKey getArmorSetKey() { return armorSet; }
    @Override public NamespacedKey getDurabilityKey() { return durability; }
    @Override public NamespacedKey getMaxDurabilityKey() { return maxDurability; }
    @Override public NamespacedKey getItemIdKey() { return itemId; }
    @Override public NamespacedKey getMapVersionKey() { return mapVersion; }

    @Override
    public NamespacedKey key(String key) {
        return cache.computeIfAbsent(key.toLowerCase(), k -> new NamespacedKey(root, k));
    }
}