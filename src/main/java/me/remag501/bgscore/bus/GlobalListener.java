package me.remag501.bgscore.bus;

import me.remag501.bgscore.BGSCore;
import org.bukkit.Bukkit;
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
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;

import java.util.UUID;

public class GlobalListener implements Listener {

    private void post(Event event, UUID uuid) {
        BGSCore.getInstance().getEventBus().post(event, uuid);
    }

    // --- Combat & Damage ---

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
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
        BGSCore.getInstance().getEventBus().post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onQuit(PlayerQuitEvent event) {
        BGSCore.getInstance().getEventBus().post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        BGSCore.getInstance().getEventBus().post(event, event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        BGSCore.getInstance().getEventBus().post(event, event.getPlayer().getUniqueId());
    }

}
