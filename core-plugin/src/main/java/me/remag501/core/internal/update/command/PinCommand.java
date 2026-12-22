package me.remag501.core.internal.update.command;

import me.remag501.core.internal.update.UpdateManager;
import me.remag501.core.internal.update.UpdateMessageUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.List;

/** {@code /bgs pin <plugin> [version]}: hold a plugin on a version (default: the installed one). */
public final class PinCommand implements CommandExecutor, TabCompleter {

    private final UpdateManager updates;

    public PinCommand(UpdateManager updates) {
        this.updates = updates;
    }

    @SuppressWarnings("java:S3516") // Bukkit contract: true = handled; false would print the usage line
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(UpdateMessageUtil.error("Usage: /bgs pin <plugin> [version]"));
            return true;
        }
        UpdateCommandUtil.withPlugin(updates, sender, args[0],
                s -> updates.pin(sender, s, args.length > 1 ? args[1] : null));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) {
            return UpdateCommandUtil.filter(updates.pluginNames(), args[0]);
        }
        return args.length == 2 ? UpdateCommandUtil.filter(UpdateCommandUtil.versionsOf(updates, args[0]).stream()
                .filter(v -> !v.equals("latest") && !v.equals("rc")).toList(), args[1]) : List.of();
    }
}
