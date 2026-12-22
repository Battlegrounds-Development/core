package me.remag501.core.internal.combat;

import me.remag501.core.api.combat.TargetCategory;
import me.remag501.core.api.combat.WeaponType;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Boss;
import org.bukkit.entity.ComplexLivingEntity;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Raider;
import org.bukkit.entity.Witch;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;

public class CombatMathListener implements Listener {

    private final CombatManager combatManager;

    public CombatMathListener(CombatManager combatManager) {
        this.combatManager = combatManager;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCombatMath(EntityDamageByEntityEvent event) {
        // Identify Attacker & Victim
        Entity attacker = event.getDamager();
        Entity victim = event.getEntity();

        // Map to your Enums
        WeaponType weapon = identifyWeapon(attacker);
        TargetCategory victimCategory = identifyCategory(victim);
        // Source defense is about what hit the victim: the shooter for projectiles
        TargetCategory attackerCategory = identifyCategory(
                attacker instanceof Projectile proj && proj.getShooter() instanceof Entity shooter ? shooter : attacker);

        // Calculate
        float finalDamage = combatManager.calculateFinalDamage(
                attacker.getUniqueId(),
                victim.getUniqueId(),
                (float) event.getDamage(),
                weapon,
                victimCategory,
                attackerCategory
        );

        // Mutate the event so following listeners see the new value
        event.setDamage(finalDamage);
    }

    private WeaponType identifyWeapon(Entity damager) {
        // Handle Projectiles
        if (damager instanceof Projectile proj) {

            // Use AbstractArrow to access 1.21+ getWeapon()
            if (proj instanceof AbstractArrow arrow) {
                ItemStack weapon = arrow.getWeapon();
                if (weapon != null && !weapon.getType().isAir()) {
                    return mapMaterialToType(weapon.getType());
                }
            }

            // Fallback for non-arrow projectiles (Snowballs, Potions)
            // or cases where getWeapon() is null
            if (proj.getShooter() instanceof LivingEntity shooter) {
                return getHandWeapon(shooter);
            }
        }

        // Handle Melee
        if (damager instanceof LivingEntity living) {
            return getHandWeapon(living);
        }

        return WeaponType.OTHER;
    }

    private WeaponType getHandWeapon(LivingEntity entity) {
        if (entity.getEquipment() == null) return WeaponType.OTHER;
        ItemStack item = entity.getEquipment().getItemInMainHand();
        return mapMaterialToType(item.getType());
    }

    private WeaponType mapMaterialToType(Material mat) {
        if (mat.isAir()) return WeaponType.OTHER;

        String name = mat.name();
        if (name.contains("SWORD")) return WeaponType.SWORD;
        if (name.contains("AXE") && !name.contains("PICKAXE")) return WeaponType.AXE;
        if (mat == Material.BOW) return WeaponType.BOW;
        if (mat == Material.CROSSBOW) return WeaponType.CROSSBOW;
        if (mat == Material.TRIDENT) return WeaponType.TRIDENT;
        if (mat == Material.MACE) return WeaponType.MACE;

        return WeaponType.OTHER;
    }

    private TargetCategory identifyCategory(Entity entity) {
        if (entity instanceof Player) return TargetCategory.PLAYERS;
        if (entity instanceof Boss || entity instanceof ComplexLivingEntity) return TargetCategory.BOSS;
        if (!(entity instanceof LivingEntity living)) return TargetCategory.GENERIC;

        EntityType type = living.getType();

        // 1.21.8+ Tag-based identification
        if (Tag.ENTITY_TYPES_SENSITIVE_TO_SMITE.isTagged(type)) return TargetCategory.UNDEAD;
        if (Tag.ENTITY_TYPES_SENSITIVE_TO_BANE_OF_ARTHROPODS.isTagged(type)) return TargetCategory.ARTHROPOD;
        if (Tag.ENTITY_TYPES_SENSITIVE_TO_IMPALING.isTagged(type)) return TargetCategory.WATER;

        if (living instanceof Raider && !(living instanceof Witch)) return TargetCategory.ILLAGER;

        return TargetCategory.NON_PLAYER;
    }
}