package me.remag501.core.internal.update.command;

import me.remag501.core.internal.update.UpdateManager;
import me.remag501.core.internal.update.UpdateMessageUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.List;

/** {@code /bgs rollback <plugin>}: stage the previous jar from backups (works offline). */
public final class RollbackCommand implements CommandExecutor, TabCompleter {

    private final UpdateManager updates;

    public RollbackCommand(UpdateManager updates) {
        this.updates = updates;
    }

    @SuppressWarnings("java:S3516") // Bukkit contract: true = handled; false would print the usage line
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(UpdateMessageUtil.error("Usage: /bgs rollback <plugin>"));
            return true;
        }
        updates.rollback(sender, args[0]);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        return args.length == 1 ? UpdateCommandUtil.filter(updates.pluginNames(), args[0]) : List.of();
    }
}
