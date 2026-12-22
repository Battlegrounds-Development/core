package me.remag501.core.internal.update.command;

import me.remag501.core.internal.update.UpdateChecker.PluginStatus;
import me.remag501.core.internal.update.UpdateChecker.Report;
import me.remag501.core.internal.update.UpdateChecker.State;
import me.remag501.core.internal.update.UpdateManager;
import me.remag501.core.internal.update.UpdateMessageUtil;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

/** Stateless helpers shared by the updater's {@code /bgs} commands. */
final class UpdateCommandUtil {

    private UpdateCommandUtil() {
    }

    /** Shows the status table, running a check first if there's no result yet. */
    static void showStatus(UpdateManager updates, CommandSender sender) {
        Optional<Report> report = updates.lastReport();
        if (report.isEmpty()) {
            sender.sendMessage(UpdateMessageUtil.info("Checking GitHub…"));
            updates.checkNow(r -> UpdateMessageUtil.statusTable(r, updates.staged(), false).forEach(sender::sendMessage));
            return;
        }
        UpdateMessageUtil.statusTable(report.get(), updates.staged(), updates.isChecking())
                .forEach(sender::sendMessage);
    }

    /** Runs {@code action} with the last report, or after a check if there isn't one yet. */
    static void withReport(UpdateManager updates, CommandSender sender, Consumer<Report> action) {
        Optional<Report> report = updates.lastReport();
        if (report.isPresent()) {
            action.accept(report.get());
            return;
        }
        sender.sendMessage(UpdateMessageUtil.info("Checking GitHub…"));
        updates.checkNow(action);
    }

    /**
     * The status of the plugin {@code query} names. Tells the sender and returns empty when the
     * name is unknown or the plugin couldn't be checked.
     */
    static Optional<PluginStatus> findChecked(UpdateManager updates, CommandSender sender, Report report,
                                              String query) {
        Optional<PluginStatus> s = report.find(query);
        if (s.isEmpty()) {
            sender.sendMessage(UpdateMessageUtil.error("Unknown BGS plugin '" + query + "'. Try: "
                    + String.join(", ", updates.pluginNames())));
            return Optional.empty();
        }
        if (s.get().state() == State.ERROR) {
            sender.sendMessage(UpdateMessageUtil.error("Couldn't check " + s.get().plugin().name()
                    + ": " + s.get().error()));
            return Optional.empty();
        }
        return s;
    }

    /** Runs {@code action} with a plugin's status, after the same checks as {@link #findChecked}. */
    static void withPlugin(UpdateManager updates, CommandSender sender, String query, Consumer<PluginStatus> action) {
        withReport(updates, sender, report -> findChecked(updates, sender, report, query).ifPresent(action));
    }

    /** True if the sender may install or change updates; tells them otherwise. */
    static boolean requireInstall(CommandSender sender) {
        if (sender.hasPermission(UpdateManager.INSTALL_PERMISSION)) {
            return true;
        }
        sender.sendMessage(UpdateMessageUtil.error("You need " + UpdateManager.INSTALL_PERMISSION
                + " to install or change updates."));
        return false;
    }

    /** Version suggestions for a plugin: "latest", "rc", then every release. */
    static List<String> versionsOf(UpdateManager updates, String plugin) {
        Optional<Report> report = updates.lastReport();
        if (report.isEmpty()) {
            return List.of("latest");
        }
        List<String> out = new ArrayList<>(List.of("latest", "rc"));
        report.get().find(plugin).ifPresent(s -> s.releases().forEach(r -> out.add(r.version().toString())));
        return out;
    }

    /** Options that start with {@code prefix}, ignoring case. */
    static List<String> filter(List<String> options, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(p)).toList();
    }
}
