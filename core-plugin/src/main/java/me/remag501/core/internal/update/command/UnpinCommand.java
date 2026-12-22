package me.remag501.core.internal.update.command;

import me.remag501.core.internal.update.UpdateManager;
import me.remag501.core.internal.update.UpdateMessageUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.List;

/** {@code /bgs unpin <plugin>}: the plugin follows its update channel again. */
public final class UnpinCommand implements CommandExecutor, TabCompleter {

    private final UpdateManager updates;

    public UnpinCommand(UpdateManager updates) {
        this.updates = updates;
    }

    @SuppressWarnings("java:S3516") // Bukkit contract: true = handled; false would print the usage line
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(UpdateMessageUtil.error("Usage: /bgs unpin <plugin>"));
            return true;
        }
        UpdateCommandUtil.withPlugin(updates, sender, args[0], s -> updates.unpin(sender, s));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        return args.length == 1 ? UpdateCommandUtil.filter(updates.pinnedRepos(), args[0]) : List.of();
    }
}
