package me.remag501.core.internal.update.command;

import me.remag501.core.internal.update.UpdateManager;
import me.remag501.core.internal.update.UpdateMessageUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.List;

/** {@code /bgs versions <plugin> [page]}: every release of a plugin. */
public final class VersionsCommand implements CommandExecutor, TabCompleter {

    private final UpdateManager updates;

    public VersionsCommand(UpdateManager updates) {
        this.updates = updates;
    }

    @SuppressWarnings("java:S3516") // Bukkit contract: true = handled; false would print the usage line
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(UpdateMessageUtil.error("Usage: /bgs versions <plugin> [page]"));
            return true;
        }
        int page = 1;
        if (args.length > 1) {
            try {
                page = Integer.parseInt(args[1]);
            } catch (NumberFormatException ignored) {
                // page 1
            }
        }
        int p = page;
        UpdateCommandUtil.withReport(updates, sender, report ->
                UpdateCommandUtil.findChecked(updates, sender, report, args[0])
                        .ifPresent(s -> UpdateMessageUtil.versions(s, p).forEach(sender::sendMessage)));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        return args.length == 1 ? UpdateCommandUtil.filter(updates.pluginNames(), args[0]) : List.of();
    }
}
