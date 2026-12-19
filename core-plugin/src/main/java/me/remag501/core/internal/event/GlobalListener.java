package me.remag501.core.internal.event;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerLevelChangeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.event.player.PlayerToggleSprintEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldUnloadEvent;

import java.util.UUID;
import java.util.function.Predicate;

public class GlobalListener implements Listener {

    private final EventRegistry eventRegistry;

    public GlobalListener(EventRegistry eventRegistry) {
        this.eventRegistry = eventRegistry;
    }

    // Bukkit delivers an EntityDamageByEntityEvent to BOTH damage handlers below (it shares
    // EntityDamageEvent's HandlerList). Split subscriptions between them so each runs once:
    // EntityDamageByEntityEvent subscriptions run from onDamage, everything else from onGeneralDamage.
    private static final Predicate<Class<? extends Event>> BY_ENTITY_SUBSCRIPTIONS =
            EntityDamageByEntityEvent.class::isAssignableFrom;
    private static final Predicate<Class<? extends Event>> OTHER_DAMAGE_SUBSCRIPTIONS =
            BY_ENTITY_SUBSCRIPTIONS.negate();

    private void post(Event event, UUID uuid) {
        eventRegistry.post(event, uuid);
    }

    private static UUID playerId(Entity entity) {
        return entity instanceof Player player ? player.getUniqueId() : null;
    }

    /** The attacking player, or the player who shot the projectile; null otherwise. */
    private static UUID attackerId(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player attacker) return attacker.getUniqueId();
        if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player shooter) {
            return shooter.getUniqueId();
        }
        return null;
    }

    // --- Combat & Damage ---

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        // Global listeners, then the attacker/shooter's and the victim's scoped listeners
        eventRegistry.post(event, BY_ENTITY_SUBSCRIPTIONS, attackerId(event), playerId(event.getEntity()));
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onGeneralDamage(EntityDamageEvent event) {
        UUID attacker = event instanceof EntityDamageByEntityEvent byEntity ? attackerId(byEntity) : null;
        eventRegistry.post(event, OTHER_DAMAGE_SUBSCRIPTIONS, playerId(event.getEntity()), attacker);
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onDeath(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        post(event, killer != null ? killer.getUniqueId() : null);
    }

    // --- Movement & State ---

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onSprint(PlayerToggleSprintEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onFlight(PlayerToggleFlightEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    // --- Interactions ---

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractAtEntityEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onAnimation(PlayerAnimationEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    // --- Items & Inventory ---

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player) {
            post(event, player.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        post(event, event.getWhoClicked().getUniqueId());
    }

    @EventHandler
    public void onPlayerDamage(PlayerItemDamageEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    // --- Player State & World ---

    @EventHandler(priority = EventPriority.NORMAL)
    public void onJoin(PlayerJoinEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onQuit(PlayerQuitEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onWorldLoad(WorldLoadEvent event) {
        post(event, null);
    }
    @EventHandler(priority = EventPriority.NORMAL)
    public void onWorldUnload(WorldUnloadEvent event) {
        post(event, null);
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onCommand(PlayerCommandPreprocessEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onTeleport(PlayerTeleportEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onLevelChange(PlayerLevelChangeEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onExpChange(PlayerExpChangeEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onFoodLevelChange(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player) {
            post(event, player.getUniqueId());
        }
    }

    @EventHandler
    public void onPotionEffect(EntityPotionEffectEvent event) {
        if (event.getEntity() instanceof Player player) {
            post(event, player.getUniqueId());
        }
    }

    @EventHandler
    public void onRegainHealth(EntityRegainHealthEvent event) {
        if (event.getEntity() instanceof Player player) {
            post(event, player.getUniqueId());
        }
    }

    @EventHandler
    public void onHotbarSwitch(PlayerItemHeldEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onGlide(EntityToggleGlideEvent event) {
        if (event.getEntity() instanceof Player player) {
            post(event, player.getUniqueId());
        }
    }

    // --- Lifecycle ---

    /** Drops a plugin's subscriptions when it disables, so handlers from an unloaded plugin never run. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPluginDisable(PluginDisableEvent event) {
        eventRegistry.unregisterPlugin(event.getPlugin());
    }
}
