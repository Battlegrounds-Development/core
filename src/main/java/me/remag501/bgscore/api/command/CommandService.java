package me.remag501.bgscore.api.command;

import org.bukkit.command.CommandExecutor;

public interface CommandService {

    void registerSubcommand(String label, CommandExecutor executor);
}