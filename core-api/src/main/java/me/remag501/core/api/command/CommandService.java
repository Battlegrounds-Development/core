package me.remag501.core.api.command;

import org.bukkit.command.CommandExecutor;

public interface CommandService {

    void registerSubcommand(String label, CommandExecutor executor);

    /**
     * Registers a /bgs subcommand that only senders with {@code permission} can run or see in tab
     * completion. A null or blank permission means everyone.
     */
    default void registerSubcommand(String label, CommandExecutor executor, String permission) {
        registerSubcommand(label, executor);
    }
}