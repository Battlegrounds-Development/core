package me.remag501.bgscore.internal.namespace;

import me.remag501.bgscore.api.namespace.NamespaceService;
import org.bukkit.NamespacedKey;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class NamespaceManager implements NamespaceService {

    private final String root = "bgs";
    private final Map<String, NamespacedKey> cache = new ConcurrentHashMap<>();

    // Core Keys
    private final NamespacedKey perkId, rarity, armorSet, durability, maxDurability, itemId;

    // Armor Set & Utility Keys
    private final NamespacedKey repairKit, repairKitTier, vampireKillMark, batFormOwner;

    // Adventure
    private final NamespacedKey mapVersion, worldIdKey;

    // Items
    private final NamespacedKey customItemKey;

    public NamespaceManager() {
        // Core Logic
        this.perkId = new NamespacedKey(root, "perk_id");
        this.rarity = new NamespacedKey(root, "rarity");
        this.itemId = new NamespacedKey(root, "item_id");

        // Armor Set
        this.armorSet = new NamespacedKey(root, "armor_set");
        this.durability = new NamespacedKey(root, "internal_durability");
        this.maxDurability = new NamespacedKey(root, "internal_max_durability");
        this.repairKit = new NamespacedKey(root, "is_repair_kit");
        this.repairKitTier = new NamespacedKey(root, "repair_kit_tier");
        this.vampireKillMark = new NamespacedKey(root, "vampire_kill_mark");
        this.batFormOwner = new NamespacedKey(root, "bat_form_owner");

        // Adventure
        this.mapVersion = new NamespacedKey(root, "map_version");
        this.worldIdKey = new NamespacedKey(root, "world_id");

        this.customItemKey = new NamespacedKey(root, "custom_item_id");
    }

    // --- Perk Getters ---
    @Override public NamespacedKey getPerkIdKey() { return perkId; }
    @Override public NamespacedKey getRarityKey() { return rarity; }
    @Override public NamespacedKey getArmorSetKey() { return armorSet; }
    @Override public NamespacedKey getDurabilityKey() { return durability; }
    @Override public NamespacedKey getMaxDurabilityKey() { return maxDurability; }
    @Override public NamespacedKey getItemIdKey() { return itemId; }

    // --- Armor Set Getters ---
    @Override public NamespacedKey getRepairKitKey() { return repairKit; }
    @Override public NamespacedKey getRepairKitTierKey() { return repairKitTier; }
    @Override public NamespacedKey getVampireKillMarkKey() { return vampireKillMark; }
    @Override public NamespacedKey getBatFormOwnerKey() { return batFormOwner; }

    // --- Adventure Getters ---
    @Override public NamespacedKey getMapVersionKey() { return mapVersion; }
    @Override public NamespacedKey getWorldIdKey() { return worldIdKey; }

    // --- Item Getters ---
    @Override public NamespacedKey getCustomItemKey() { return customItemKey; }

    /**
     * Dynamic key for Necromancer ownership.
     * Minecraft keys must be lowercase.
     */
    @Override
    public NamespacedKey getNecromancerNamespace(String uuid) {
        // UUIDs contain hyphens which are legal, but we lowercase just in case
        return key("necromancer_" + uuid.toLowerCase());
    }

    @Override
    public NamespacedKey getMapVersionNamespace(String worldName) {
        return key("map_version_" + worldName);
    }

    @Override
    public NamespacedKey key(String key) {
        return cache.computeIfAbsent(key.toLowerCase(), k -> new NamespacedKey(root, k));
    }
}