package me.remag501.core.internal.update.command;

import me.remag501.core.internal.update.UpdateManager;
import me.remag501.core.internal.update.UpdateMessageUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.List;

/** {@code /bgs install [plugin] [version|latest|rc]}: add a BGS plugin that isn't installed yet. */
public final class InstallCommand implements CommandExecutor, TabCompleter {

    private final UpdateManager updates;

    public InstallCommand(UpdateManager updates) {
        this.updates = updates;
    }

    @SuppressWarnings("java:S3516") // Bukkit contract: true = handled; false would print the usage line
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(UpdateMessageUtil.installable(updates.installable()));
            return true;
        }
        updates.installNew(sender, args[0], args.length > 1 ? args[1] : null);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) {
            return UpdateCommandUtil.filter(updates.installable(), args[0]);
        }
        return args.length == 2 ? UpdateCommandUtil.filter(List.of("latest", "rc"), args[1]) : List.of();
    }
}
