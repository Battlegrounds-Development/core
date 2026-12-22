package me.remag501.core.internal.update.command;

import me.remag501.core.internal.update.ReleaseInfo;
import me.remag501.core.internal.update.UpdateChecker.PluginStatus;
import me.remag501.core.internal.update.UpdateChecker.Report;
import me.remag501.core.internal.update.UpdateManager;
import me.remag501.core.internal.update.UpdateMessageUtil;
import me.remag501.core.internal.update.Version;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** {@code /bgs update [check | <plugin|all> [version|latest]]}. */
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
                UpdateMessageUtil.statusTable(report, false).forEach(sender::sendMessage);
            });
            return true;
        }
        UpdateCommandUtil.withReport(updates, sender, report -> manualUpdate(sender, report, first,
                args.length > 1 ? args[1] : null));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) {
            List<String> out = new ArrayList<>(List.of("check", "all"));
            out.addAll(updates.pluginNames());
            return UpdateCommandUtil.filter(out, args[0]);
        }
        if (args.length == 2) {
            return UpdateCommandUtil.filter(UpdateCommandUtil.versionsOf(updates, args[0]), args[1]);
        }
        return List.of();
    }

    /** The status table, after a check if there's no result yet. */
    private void showStatus(CommandSender sender) {
        Optional<Report> report = updates.lastReport();
        if (report.isEmpty()) {
            sender.sendMessage(UpdateMessageUtil.info("Checking GitHub…"));
            updates.checkNow(r -> UpdateMessageUtil.statusTable(r, false).forEach(sender::sendMessage));
            return;
        }
        UpdateMessageUtil.statusTable(report.get(), updates.isChecking()).forEach(sender::sendMessage);
    }

    private void manualUpdate(CommandSender sender, Report report, String which, String version) {
        if (which.equals("all")) {
            List<PluginStatus> todo = report.actionable();
            if (todo.isEmpty()) {
                sender.sendMessage(UpdateMessageUtil.info("Every BGS plugin is up to date."));
                return;
            }
            for (PluginStatus s : todo) {
                sender.sendMessage(UpdateMessageUtil.manualDownload(s.plugin(), s.target().orElseThrow()));
            }
            return;
        }
        Optional<PluginStatus> found = UpdateCommandUtil.findChecked(updates, sender, report, which);
        if (found.isEmpty()) {
            return;
        }
        PluginStatus s = found.get();
        Optional<ReleaseInfo> target;
        if (version == null || version.equalsIgnoreCase("latest")) {
            target = s.target();
        } else {
            Optional<Version> wanted = Version.parse(version);
            target = wanted.flatMap(v -> s.releases().stream().filter(r -> r.version().equals(v)).findFirst());
            if (target.isEmpty()) {
                sender.sendMessage(UpdateMessageUtil.error("No release " + version + " of " + s.plugin().name()
                        + ". See /bgs versions " + s.plugin().shortName()));
                return;
            }
        }
        if (target.isEmpty()) {
            sender.sendMessage(UpdateMessageUtil.info(s.plugin().name() + " has no release to install yet."));
            return;
        }
        if (version == null && !s.actionable()) {
            sender.sendMessage(UpdateMessageUtil.info(s.plugin().name() + " " + s.plugin().installedText()
                    + " is already up to date."));
            return;
        }
        sender.sendMessage(UpdateMessageUtil.manualDownload(s.plugin(), target.get()));
    }
}
