package me.remag501.core.internal.update.command;

import me.remag501.core.internal.update.UpdateChecker.Report;
import me.remag501.core.internal.update.UpdateManager;
import me.remag501.core.internal.update.UpdateMessageUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** {@code /bgs update [check | cancel <plugin|all> | <plugin|all> [version|latest|rc]]}. */
public final class UpdateCommand implements CommandExecutor, TabCompleter {

    private final UpdateManager updates;

    public UpdateCommand(UpdateManager updates) {
        this.updates = updates;
    }

    @SuppressWarnings("java:S3516") // Bukkit contract: true = handled; false would print the usage line
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            showStatus(sender);
            return true;
        }
        String first = args[0].toLowerCase(Locale.ROOT);
        if (first.equals("check")) {
            sender.sendMessage(UpdateMessageUtil.info("Checking GitHub…"));
            updates.checkNow(report -> {
                updates.logSummary(report);
                UpdateMessageUtil.statusTable(report, updates.staged(), false).forEach(sender::sendMessage);
            });
            return true;
        }
        if (!UpdateCommandUtil.requireInstall(sender)) {
            return true;
        }
        if (first.equals("cancel")) {
            updates.cancel(sender, args.length > 1 ? args[1] : null);
            return true;
        }
        String version = args.length > 1 ? args[1] : null;
        UpdateCommandUtil.withReport(updates, sender, report -> updates.install(sender, report, first, version));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        boolean canInstall = sender.hasPermission(UpdateManager.INSTALL_PERMISSION);
        if (args.length == 1) {
            List<String> out = new ArrayList<>(List.of("check"));
            if (canInstall) {
                out.addAll(List.of("all", "cancel"));
                out.addAll(updates.pluginNames());
            }
            return UpdateCommandUtil.filter(out, args[0]);
        }
        if (args.length == 2 && canInstall) {
            if (args[0].equalsIgnoreCase("cancel")) {
                List<String> out = new ArrayList<>(List.of("all"));
                out.addAll(updates.stagedNames());
                return UpdateCommandUtil.filter(out, args[1]);
            }
            return UpdateCommandUtil.filter(UpdateCommandUtil.versionsOf(updates, args[0]), args[1]);
        }
        return List.of();
    }

    /** The status table, after a check if there's no result yet. */
    private void showStatus(CommandSender sender) {
        Optional<Report> report = updates.lastReport();
        if (report.isEmpty()) {
            sender.sendMessage(UpdateMessageUtil.info("Checking GitHub…"));
            updates.checkNow(r -> UpdateMessageUtil.statusTable(r, updates.staged(), false).forEach(sender::sendMessage));
            return;
        }
        UpdateMessageUtil.statusTable(report.get(), updates.staged(), updates.isChecking())
                .forEach(sender::sendMessage);
    }
}
