package me.remag501.bgscore.internal.combat;

import me.remag501.bgscore.api.combat.CombatStatsService;
import me.remag501.bgscore.api.combat.TargetCategory;
import me.remag501.bgscore.api.combat.WeaponType;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class CombatManager implements CombatStatsService {

    // Storage: Player UUID -> Source Name (e.g. "bloodied_perk") -> Enum Map of Multipliers
    private final Map<UUID, Map<String, Map<WeaponType, Float>>> weaponDamageMods = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Map<TargetCategory, Float>>> targetDamageMods = new ConcurrentHashMap<>();

    private final Map<UUID, Map<String, Map<WeaponType, Float>>> weaponDefenseMods = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Map<TargetCategory, Float>>> sourceDefenseMods = new ConcurrentHashMap<>();

    // --- DAMAGE MODIFIERS (Attacker) ---

    @Override
    public void setWeaponDamageMod(UUID player, String source, float multiplier, WeaponType... types) {
        weaponDamageMods.computeIfAbsent(player, k -> new HashMap<>())
                .computeIfAbsent(source, k -> new EnumMap<>(WeaponType.class));

        Map<WeaponType, Float> sourceMap = weaponDamageMods.get(player).get(source);
        for (WeaponType type : types) sourceMap.put(type, multiplier);
    }

    @Override
    public void setTargetDamageMod(UUID player, String source, float multiplier, TargetCategory... categories) {
        targetDamageMods.computeIfAbsent(player, k -> new HashMap<>())
                .computeIfAbsent(source, k -> new EnumMap<>(TargetCategory.class));

        Map<TargetCategory, Float> sourceMap = targetDamageMods.get(player).get(source);
        for (TargetCategory cat : categories) sourceMap.put(cat, multiplier);
    }

    // --- DEFENSE MODIFIERS (Victim) ---

    @Override
    public void setWeaponDefenseMod(UUID player, String source, float multiplier, WeaponType... types) {
        weaponDefenseMods.computeIfAbsent(player, k -> new HashMap<>())
                .computeIfAbsent(source, k -> new EnumMap<>(WeaponType.class));

        Map<WeaponType, Float> sourceMap = weaponDefenseMods.get(player).get(source);
        for (WeaponType type : types) sourceMap.put(type, multiplier);
    }

    @Override
    public void setSourceDefenseMod(UUID player, String source, float multiplier, TargetCategory... categories) {
        sourceDefenseMods.computeIfAbsent(player, k -> new HashMap<>())
                .computeIfAbsent(source, k -> new EnumMap<>(TargetCategory.class));

        Map<TargetCategory, Float> sourceMap = sourceDefenseMods.get(player).get(source);
        for (TargetCategory cat : categories) sourceMap.put(cat, multiplier);
    }

    @Override
    public void removeAllMods(UUID player, String source) {
        if (weaponDamageMods.containsKey(player)) weaponDamageMods.get(player).remove(source);
        if (targetDamageMods.containsKey(player)) targetDamageMods.get(player).remove(source);
        if (weaponDefenseMods.containsKey(player)) weaponDefenseMods.get(player).remove(source);
        if (sourceDefenseMods.containsKey(player)) sourceDefenseMods.get(player).remove(source);
    }

    // --- THE CALCULATOR ---

    @Override
    public float calculateFinalDamage(UUID attackerId, UUID victimId, float baseDamage, WeaponType weapon, TargetCategory target) {
        float multiplier = 1.0f;

        // 1. Attacker Axis: Weapon (e.g., Swords) & Target (e.g., Zombies)
        multiplier *= getStackedMultiplier(weaponDamageMods, attackerId, weapon);
        multiplier *= getStackedMultiplier(targetDamageMods, attackerId, target);

        // 2. Victim Axis: Weapon Defense (e.g., vs Maces) & Source Defense (e.g., vs Players)
        multiplier *= getStackedMultiplier(weaponDefenseMods, victimId, weapon);
        multiplier *= getStackedMultiplier(sourceDefenseMods, victimId, target); // Target here is the Attacker's Category

        return baseDamage * multiplier;
    }

    /**
     * Iterates through all registered sources (Perks, Armor, etc.) and multiplies them together.
     */
    private <T extends Enum<T>> float getStackedMultiplier(Map<UUID, Map<String, Map<T, Float>>> storage, UUID player, T type) {
        Map<String, Map<T, Float>> playerMods = storage.get(player);
        if (playerMods == null) return 1.0f;

        float total = 1.0f;
        for (Map<T, Float> sourceMap : playerMods.values()) {
            // Check specific type first, then fallback to ALL
            Float val = sourceMap.get(type);
            if (val == null) val = sourceMap.getOrDefault(null, 1.0f); // EnumMap uses null for ALL usually, or we can use a specific constant

            // Note: If you use ALL as a specific enum entry:
            // val = sourceMap.getOrDefault(type, sourceMap.getOrDefault(WeaponType.ALL, 1.0f));

            total *= val;
        }
        return total;
    }
}