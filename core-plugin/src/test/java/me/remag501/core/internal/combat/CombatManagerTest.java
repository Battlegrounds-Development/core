package me.remag501.core.internal.combat;

import me.remag501.core.api.combat.TargetCategory;
import me.remag501.core.api.combat.WeaponType;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CombatManagerTest {

    private final CombatManager combat = new CombatManager();
    private final UUID attacker = UUID.randomUUID();
    private final UUID victim = UUID.randomUUID();

    @Test
    void noModsLeavesDamageUnchanged() {
        assertEquals(10f, combat.calculateFinalDamage(attacker, victim, 10f, WeaponType.SWORD, TargetCategory.UNDEAD));
    }

    @Test
    void weaponAllAppliesToEveryWeapon() {
        combat.setWeaponDamageMod(attacker, "perk", 1.5f, WeaponType.ALL);

        assertEquals(15f, combat.calculateFinalDamage(attacker, victim, 10f, WeaponType.AXE, TargetCategory.PLAYERS));
    }

    @Test
    void specificTypeWinsOverAllWithinOneSource() {
        combat.setWeaponDamageMod(attacker, "perk", 1.5f, WeaponType.ALL);
        combat.setWeaponDamageMod(attacker, "perk", 2f, WeaponType.SWORD);

        assertEquals(20f, combat.calculateFinalDamage(attacker, victim, 10f, WeaponType.SWORD, TargetCategory.PLAYERS));
        assertEquals(15f, combat.calculateFinalDamage(attacker, victim, 10f, WeaponType.BOW, TargetCategory.PLAYERS));
    }

    @Test
    void targetAllAppliesToEveryCategory() {
        combat.setTargetDamageMod(attacker, "perk", 2f, TargetCategory.ALL);

        assertEquals(20f, combat.calculateFinalDamage(attacker, victim, 10f, WeaponType.OTHER, TargetCategory.BOSS));
    }

    @Test
    void sourceDefenseMatchesTheAttackersCategory() {
        // Golem Buster style: reduced damage from non-player mobs
        combat.setSourceDefenseMod(victim, "armor", 0.5f, TargetCategory.NON_PLAYER);

        // A mob (NON_PLAYER) hits a player (PLAYERS)
        assertEquals(5f, combat.calculateFinalDamage(attacker, victim, 10f, WeaponType.OTHER,
                TargetCategory.PLAYERS, TargetCategory.NON_PLAYER));
        // A player hits a player: not reduced
        assertEquals(10f, combat.calculateFinalDamage(attacker, victim, 10f, WeaponType.OTHER,
                TargetCategory.PLAYERS, TargetCategory.PLAYERS));
    }

    @Test
    void targetDamageMatchesTheVictimsCategory() {
        combat.setTargetDamageMod(attacker, "armor", 1.5f, TargetCategory.NON_PLAYER);

        assertEquals(15f, combat.calculateFinalDamage(attacker, victim, 10f, WeaponType.OTHER,
                TargetCategory.NON_PLAYER, TargetCategory.PLAYERS));
    }

    @Test
    void sourcesStackMultiplicatively() {
        combat.setWeaponDamageMod(attacker, "a", 2f, WeaponType.SWORD);
        combat.setWeaponDamageMod(attacker, "b", 1.5f, WeaponType.ALL);

        assertEquals(30f, combat.calculateFinalDamage(attacker, victim, 10f, WeaponType.SWORD, TargetCategory.PLAYERS));
    }
}
