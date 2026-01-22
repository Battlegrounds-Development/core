package me.remag501.bgscore.bus;

import me.remag501.bgscore.BGSCore;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;

public class GlobalListener implements Listener {

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
//    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true) // Will not work if clicking on air block (less optimal for custom items)
    public void onInteract(PlayerInteractEvent event) {
        // 1. If you don't see THIS, the GlobalListener itself isn't registered correctly
        Bukkit.getLogger().info("[BGSCore-Global] Bukkit sent an interact event for: " + event.getPlayer().getName());

        if (BGSCore.getInstance().getEventBus() == null) {
            Bukkit.getLogger().info("[BGSCore-Global] ERROR: EventBus is NULL!");
            return;
        }

        // 2. Pass it to the Bus
        BGSCore.getInstance().getEventBus().post(event);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        BGSCore.getInstance().getEventBus().post(event);
    }
}
