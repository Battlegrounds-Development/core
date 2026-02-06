package me.remag501.bgscore.api;

import me.remag501.bgscore.api.bus.EventBus;
import org.bukkit.Bukkit;

public final class BGSApi {

    /**
     * Entry point for Ticking, Delays, and Event Subscriptions.
     */
    public static TaskHelper getTaskHelper() {
        var rsp = Bukkit.getServicesManager().getRegistration(TaskHelper.class);
        return (rsp != null) ? rsp.getProvider() : null;
    }

    /**
     * Entry point for Command Registration and Routing.
     */
    public static RootCommandRouter getCommandRouter() {
        var rsp = Bukkit.getServicesManager().getRegistration(RootCommandRouter.class);
        return (rsp != null) ? rsp.getProvider() : null;
    }
}