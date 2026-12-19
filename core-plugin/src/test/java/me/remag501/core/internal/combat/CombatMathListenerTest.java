package me.remag501.core.internal.combat;

import me.remag501.core.api.combat.TargetCategory;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CombatMathListenerTest {

    private ServerMock server;
    private CombatManager combat;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        combat = new CombatManager();
        server.getPluginManager().registerEvents(new CombatMathListener(combat), MockBukkit.createMockPlugin());
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @SuppressWarnings("removal")
    private double hit(Entity attacker, Entity victim) {
        DamageSource source = DamageSource.builder(DamageType.MOB_ATTACK)
                .withCausingEntity(attacker).withDirectEntity(attacker).build();
        EntityDamageByEntityEvent event = new EntityDamageByEntityEvent(
                attacker, victim, EntityDamageEvent.DamageCause.ENTITY_ATTACK, source, 10.0);
        server.getPluginManager().callEvent(event);
        return event.getDamage();
    }

    @Test
    void sourceDefenseUsesTheMobThatHitThePlayer() {
        PlayerMock player = server.addPlayer();
        Zombie zombie = player.getWorld().spawn(player.getLocation(), Zombie.class);
        // Whatever category the zombie maps to, the player's defense against it must apply
        combat.setSourceDefenseMod(player.getUniqueId(), "armor", 0.5f,
                TargetCategory.UNDEAD, TargetCategory.NON_PLAYER);

        assertEquals(5.0, hit(zombie, player), 1e-6);
    }

    @Test
    void sourceDefenseAgainstMobsDoesNotApplyToPlayers() {
        PlayerMock attacker = server.addPlayer();
        PlayerMock victim = server.addPlayer();
        combat.setSourceDefenseMod(victim.getUniqueId(), "armor", 0.5f,
                TargetCategory.UNDEAD, TargetCategory.NON_PLAYER);

        assertEquals(10.0, hit(attacker, victim), 1e-6);
    }
}
