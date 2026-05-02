package me.remag501.core.internal.event;

import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldUnloadEvent;

import java.util.UUID;

public class GlobalListener implements Listener {

    private final EventRegistry eventRegistry;

    public GlobalListener(EventRegistry eventRegistry) {
        this.eventRegistry = eventRegistry;
    }

    private void post(Event event, UUID uuid) {
        eventRegistry.post(event, uuid);
    }

    // --- Combat & Damage ---

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        post(event, null); // Global listeners

        // Attacker / Shooter
        if (event.getDamager() instanceof Player attacker) {
            post(event, attacker.getUniqueId());
        } else if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player shooter) {
            post(event, shooter.getUniqueId());
        }

        // Victim
        if (event.getEntity() instanceof Player victim) {
            post(event, victim.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onGeneralDamage(EntityDamageEvent event) {
        post(event, null);
        if (event.getEntity() instanceof Player player) {
            post(event, player.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onDeath(EntityDeathEvent event) {
        post(event, null);
        if (event.getEntity().getKiller() != null) {
            post(event, event.getEntity().getKiller().getUniqueId());
        }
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

    @EventHandler
    public void onGlide(PlayerToggleFlightEvent event) {
        post(event, event.getPlayer().getUniqueId());
    }

}
