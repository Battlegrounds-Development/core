package me.remag501.bgscore.bus;

import me.remag501.bgscore.BGSCore;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;

public class GlobalListener implements Listener {

    // --- Interaction & Combat ---

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent event) {
        BGSCore.getInstance().getEventBus().post(event);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        BGSCore.getInstance().getEventBus().post(event);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        BGSCore.getInstance().getEventBus().post(event);
    }

    // --- Inventory & Items ---

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        BGSCore.getInstance().getEventBus().post(event);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onItemDamage(PlayerItemDamageEvent event) {
        BGSCore.getInstance().getEventBus().post(event);
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onHold(PlayerItemHeldEvent event) {
        BGSCore.getInstance().getEventBus().post(event);
    }

    // --- Player State & World ---

    @EventHandler(priority = EventPriority.NORMAL)
    public void onJoin(PlayerJoinEvent event) {
        BGSCore.getInstance().getEventBus().post(event);
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onQuit(PlayerQuitEvent event) {
        BGSCore.getInstance().getEventBus().post(event);
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        BGSCore.getInstance().getEventBus().post(event);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        BGSCore.getInstance().getEventBus().post(event);
    }
}
