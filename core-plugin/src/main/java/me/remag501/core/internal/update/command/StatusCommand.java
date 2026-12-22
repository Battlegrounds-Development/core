package me.remag501.core.internal.update.command;

import me.remag501.core.internal.update.UpdateManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

/** {@code /bgs status}: same as {@code /bgs update} with no arguments. */
public final class StatusCommand implements CommandExecutor {

    private final UpdateManager updates;

    public StatusCommand(UpdateManager updates) {
        this.updates = updates;
    }

    @SuppressWarnings("java:S3516") // Bukkit contract: true = handled; false would print the usage line
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        UpdateCommandUtil.showStatus(updates, sender);
        return true;
    }
}
