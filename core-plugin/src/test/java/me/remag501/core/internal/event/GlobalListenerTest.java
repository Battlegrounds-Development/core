package me.remag501.core.internal.event;

import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.event.Event;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GlobalListenerTest {

    private ServerMock server;
    private EventRegistry registry;
    private PlayerMock attacker;
    private PlayerMock victim;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        Plugin plugin = MockBukkit.createMockPlugin();
        registry = new EventRegistry(Logger.getLogger("test"));
        server.getPluginManager().registerEvents(new GlobalListener(registry), plugin);
        attacker = server.addPlayer();
        victim = server.addPlayer();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private <T extends Event> AtomicInteger count(Class<T> eventClass, UUID owner) {
        AtomicInteger calls = new AtomicInteger();
        Consumer<T> handler = e -> calls.incrementAndGet();
        registry.register(eventClass, new Subscription<>(List.of(), handler, owner, "test"));
        return calls;
    }

    private EntityDamageByEntityEvent pvpHit() {
        DamageSource source = DamageSource.builder(DamageType.PLAYER_ATTACK)
                .withCausingEntity(attacker).withDirectEntity(attacker).build();
        EntityDamageByEntityEvent event = new EntityDamageByEntityEvent(
                attacker, victim, EntityDamageEvent.DamageCause.ENTITY_ATTACK, source, 4.0);
        server.getPluginManager().callEvent(event);
        return event;
    }

    @Test
    void globalDamageSubscriptionRunsOncePerHit() {
        AtomicInteger byEntity = count(EntityDamageByEntityEvent.class, null);
        AtomicInteger anyDamage = count(EntityDamageEvent.class, null);

        pvpHit();

        assertEquals(1, byEntity.get());
        assertEquals(1, anyDamage.get());
    }

    @Test
    void scopedDamageSubscriptionsRunOncePerHit() {
        AtomicInteger victimByEntity = count(EntityDamageByEntityEvent.class, victim.getUniqueId());
        AtomicInteger attackerByEntity = count(EntityDamageByEntityEvent.class, attacker.getUniqueId());
        AtomicInteger victimAnyDamage = count(EntityDamageEvent.class, victim.getUniqueId());

        pvpHit();

        assertEquals(1, victimByEntity.get());
        assertEquals(1, attackerByEntity.get());
        assertEquals(1, victimAnyDamage.get());
    }

    @Test
    void flightToggleRunsOnce() {
        AtomicInteger scoped = count(PlayerToggleFlightEvent.class, attacker.getUniqueId());
        AtomicInteger global = count(PlayerToggleFlightEvent.class, null);

        server.getPluginManager().callEvent(new PlayerToggleFlightEvent(attacker, true));

        assertEquals(1, scoped.get());
        assertEquals(1, global.get());
    }

    @Test
    void globalSubscriptionRunsOnceWhenSeveralOwnersAreInvolved() {
        AtomicInteger global = count(PlayerToggleFlightEvent.class, null);

        registry.post(new PlayerToggleFlightEvent(attacker, true), attacker.getUniqueId(), victim.getUniqueId());

        assertEquals(1, global.get());
    }

    @Test
    void failingHandlerDoesNotStopOthers() {
        Consumer<PlayerToggleFlightEvent> boom = e -> {
            throw new IllegalStateException("boom");
        };
        registry.register(PlayerToggleFlightEvent.class, new Subscription<>(List.of(), boom, null, "broken"));
        AtomicInteger after = count(PlayerToggleFlightEvent.class, attacker.getUniqueId());

        server.getPluginManager().callEvent(new PlayerToggleFlightEvent(attacker, true));

        assertEquals(1, after.get());
    }

    @Test
    void handlerMaySubscribeWhileEventIsDispatched() {
        AtomicInteger late = new AtomicInteger();
        Consumer<PlayerToggleFlightEvent> subscribesMore = e -> registry.register(PlayerToggleFlightEvent.class,
                new Subscription<PlayerToggleFlightEvent>(List.of(), x -> late.incrementAndGet(), null, "late"));
        registry.register(PlayerToggleFlightEvent.class, new Subscription<>(List.of(), subscribesMore, null, "first"));

        server.getPluginManager().callEvent(new PlayerToggleFlightEvent(attacker, true));
        server.getPluginManager().callEvent(new PlayerToggleFlightEvent(attacker, true));

        assertEquals(1, late.get());
    }

    @Test
    void unregisterRemovesScopedSubscription() {
        AtomicInteger scoped = count(PlayerToggleFlightEvent.class, attacker.getUniqueId());
        registry.unregister(attacker.getUniqueId(), "test");

        server.getPluginManager().callEvent(new PlayerToggleFlightEvent(attacker, true));

        assertEquals(0, scoped.get());
    }

    @Test
    void disablingAPluginDropsOnlyItsSubscriptions() {
        Plugin other = MockBukkit.createMockPlugin("Other");
        Plugin disabled = MockBukkit.createMockPlugin("Disabled");
        AtomicInteger kept = new AtomicInteger();
        AtomicInteger dropped = new AtomicInteger();
        registry.register(PlayerToggleFlightEvent.class, new Subscription<PlayerToggleFlightEvent>(
                List.of(), e -> kept.incrementAndGet(), attacker.getUniqueId(), "kept", other));
        registry.register(PlayerToggleFlightEvent.class, new Subscription<PlayerToggleFlightEvent>(
                List.of(), e -> dropped.incrementAndGet(), attacker.getUniqueId(), "scoped", disabled));
        registry.register(PlayerToggleFlightEvent.class, new Subscription<PlayerToggleFlightEvent>(
                List.of(), e -> dropped.incrementAndGet(), null, "global", disabled));

        server.getPluginManager().disablePlugin(disabled);
        server.getPluginManager().callEvent(new PlayerToggleFlightEvent(attacker, true));

        assertEquals(1, kept.get());
        assertEquals(0, dropped.get());
    }
}
