// Idea is this listener can be used to deregister any player who is not logged in

//package me.remag501.bgscore.listener;
//
//import org.bukkit.event.EventHandler;
//import org.bukkit.event.Listener;
//import org.bukkit.event.player.PlayerQuitEvent;
//
//public class PlayerQuit implements Listener {
//
//    // In your Core's onEnable or a separate Listener class
//    @EventHandler
//    public void onQuit(PlayerQuitEvent event) {
//        // Instantly wipe every perk, timer, and tracker for this player
//        // to prevent memory leaks and "ghost" effects.
//        this.heartbeatService.getRegistry().unregisterAll(event.getPlayer().getUniqueId());
//    }
//
//}
