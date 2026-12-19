package me.remag501.core.internal.combat;

import me.remag501.core.api.combat.CombatStatsService;
import me.remag501.core.api.combat.TargetCategory;
import me.remag501.core.api.combat.WeaponType;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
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

    /**
     * API entry point. {@code target} is used for both the attacker's target-damage mods and the victim's
     * source-defense mods; the Core's own damage listener uses
     * {@link #calculateFinalDamage(UUID, UUID, float, WeaponType, TargetCategory, TargetCategory)} instead.
     */
    @Override
    public float calculateFinalDamage(UUID attackerId, UUID victimId, float baseDamage, WeaponType weapon, TargetCategory target) {
        return calculateFinalDamage(attackerId, victimId, baseDamage, weapon, target, target);
    }

    /**
     * @param victimCategory   what was hit; matched against the attacker's target-damage mods
     * @param attackerCategory what hit it; matched against the victim's source-defense mods
     */
    public float calculateFinalDamage(UUID attackerId, UUID victimId, float baseDamage, WeaponType weapon,
                                      TargetCategory victimCategory, TargetCategory attackerCategory) {
        float multiplier = 1.0f;

        // 1. Attacker Axis: Weapon (e.g., Swords) & Target (e.g., Zombies)
        multiplier *= getStackedMultiplier(weaponDamageMods, attackerId, weapon, WeaponType.ALL);
        multiplier *= getStackedMultiplier(targetDamageMods, attackerId, victimCategory, TargetCategory.ALL);

        // 2. Victim Axis: Weapon Defense (e.g., vs Maces) & Source Defense (e.g., vs Players)
        multiplier *= getStackedMultiplier(weaponDefenseMods, victimId, weapon, WeaponType.ALL);
        multiplier *= getStackedMultiplier(sourceDefenseMods, victimId, attackerCategory, TargetCategory.ALL);

        return baseDamage * multiplier;
    }

    /**
     * Iterates through all registered sources (Perks, Armor, etc.) and multiplies them together.
     * Each source contributes its multiplier for {@code type}, or its {@code all} multiplier if it has none.
     */
    private <T extends Enum<T>> float getStackedMultiplier(Map<UUID, Map<String, Map<T, Float>>> storage, UUID player,
                                                           T type, T all) {
        Map<String, Map<T, Float>> playerMods = storage.get(player);
        if (playerMods == null) return 1.0f;

        float total = 1.0f;
        for (Map<T, Float> sourceMap : playerMods.values()) {
            // Check specific type first, then fallback to ALL
            Float val = sourceMap.get(type);
            if (val == null) val = sourceMap.getOrDefault(all, 1.0f);

            total *= val;
        }
        return total;
    }
}
