package me.remag501.core.internal.oraxen;

import io.th0rgal.oraxen.mechanics.Mechanic;
import io.th0rgal.oraxen.mechanics.MechanicFactory;
import me.remag501.core.api.BGSApi;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.persistence.PersistentDataType;

public class BgsMechanic extends Mechanic {

    private final String armorSetId;
    private final String rarity;

    public BgsMechanic(MechanicFactory mechanicFactory, ConfigurationSection section) {
        /*
         The super constructor accepts "ItemModifiers".
         We use these to inject your BGS PDC keys into the ItemBuilder.
        */
        super(mechanicFactory, section, item -> {
            String setId = section.getString("armor_set");
            String rarityVal = section.getString("rarity");

            if (setId != null) {
                item.setCustomTag(BGSApi.namespaces().getArmorSetKey(), PersistentDataType.STRING, setId);
            }
            if (rarityVal != null) {
                item.setCustomTag(BGSApi.namespaces().getRarityKey(), PersistentDataType.STRING, rarityVal);
            }
            return item;
        });

        this.armorSetId = section.getString("armor_set");
        this.rarity = section.getString("rarity");
    }

    public String getArmorSetId() { return armorSetId; }
    public String getRarity() { return rarity; }
}