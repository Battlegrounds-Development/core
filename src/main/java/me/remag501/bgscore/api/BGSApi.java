package me.remag501.bgscore.api;

import org.bukkit.Bukkit;

public final class BGSApi {

    public static TaskHelper getTaskHelper() {
        var rsp = Bukkit.getServicesManager().getRegistration(TaskHelper.class);
        return (rsp != null) ? rsp.getProvider() : null;
    }

    public static EventBus getEventBus() {
        var rsp = Bukkit.getServicesManager().getRegistration(EventBus.class);
        return (rsp != null) ? rsp.getProvider() : null;
    }
}