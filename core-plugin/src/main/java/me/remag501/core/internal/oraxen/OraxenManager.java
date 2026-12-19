package me.remag501.core.internal.oraxen;

import io.th0rgal.oraxen.api.OraxenItems;
import io.th0rgal.oraxen.mechanics.MechanicsManager;
import me.remag501.core.api.oraxen.OraxenService;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

public class OraxenManager implements OraxenService {

    @Override
    public boolean isItem(ItemStack item, String oraxenId) {
        if (item == null || item.getType().isAir()) return false;
        String id = OraxenItems.getIdByItem(item);
        return id != null && id.equalsIgnoreCase(oraxenId);
    }

    @Override
    @Nullable
    public String getId(ItemStack item) {
        if (item == null || item.getType().isAir()) return null;
        return OraxenItems.getIdByItem(item);
    }

    @Override
    @Nullable
    public ItemStack getItem(String oraxenId) {
        if (!OraxenItems.exists(oraxenId)) return null;
        return OraxenItems.getItemById(oraxenId).build();
    }

    @Override
    @Nullable
    public String getItemDisplayName(String oraxenId) {
        if (!OraxenItems.exists(oraxenId)) return null;
        String displayName = OraxenItems.getItemById(oraxenId).getDisplayName();
        if (displayName != null && !displayName.isEmpty()) {
            return displayName;
        } else {
            // Fallback to the item name if no custom display name is set
            return OraxenItems.getItemById(oraxenId).getItemName();
        }
    }

    @Override
    @Nullable
    public String getTag(ItemStack item, String tagKey) {
        if (item == null || !item.hasItemMeta()) return null;

        // 1. Priority: Check Oraxen's Custom Mechanics (RAM-cached)
        // This is the "WrappedBgs" approach we discussed.
        String oraxenId = OraxenItems.getIdByItem(item);
        if (oraxenId != null) {
            var factory = MechanicsManager.getMechanicFactory("bgs");
            if (factory != null) {
                var mechanic = (BgsMechanic) factory.getMechanic(oraxenId);
                if (mechanic != null) {
                    // Mapping specific tagKeys to mechanic methods
                    if (tagKey.equalsIgnoreCase("armor_set")) return mechanic.getArmorSetId();
                    if (tagKey.equalsIgnoreCase("rarity")) return mechanic.getRarity();
                }
            }
        }

        // 2. Fallback: Check PDC (In case the item was tagged via the "PublicBukkitValues" YAML hack)
        NamespacedKey key = new NamespacedKey("oraxen", tagKey);
        return item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }
}