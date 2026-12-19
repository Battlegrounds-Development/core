package me.remag501.core.internal.command;

import me.remag501.core.api.command.CommandService;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

public class CommandManager implements CommandService, CommandExecutor, TabCompleter, Listener {

    private record Subcommand(CommandExecutor executor, Plugin plugin) { }

    private final Map<String, Subcommand> subcommands = new ConcurrentHashMap<>();
    private final String version;

    /**
     * @param version the running BGSCore version, shown by a bare {@code /bgs}
     */
    public CommandManager(String version) {
        this.version = version;
    }

    public void registerSubcommand(String label, CommandExecutor executor) {
        registerSubcommand(label, executor, providingPlugin(executor));
    }

    void registerSubcommand(String label, CommandExecutor executor, Plugin plugin) {
        subcommands.put(label.toLowerCase(), new Subcommand(executor, plugin));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage("§e[BGS] Running Core v" + version + ". Subcommands: " + labels());
            return true;
        }

        Subcommand sub = subcommands.get(args[0].toLowerCase());
        if (sub != null) {
            // Remove the first arg ("item") so the sub-plugin only sees what comes after
            String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
            return sub.executor().onCommand(sender, cmd, args[0], subArgs);
        }

        sender.sendMessage("§cUnknown subcommand. Options: " + labels());
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        // If they are typing "/bgs <sub>", suggest the registered subcommands that match
        if (args.length == 1) {
            return StringUtil.copyPartialMatches(args[0], labels(), new ArrayList<>());
        }

        // If they typed "/bgs item ", try to get tab completions from the ItemsBGS plugin
        if (args.length > 1) {
            Subcommand sub = subcommands.get(args[0].toLowerCase());
            if (sub != null && sub.executor() instanceof TabCompleter completer) {
                String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
                return completer.onTabComplete(sender, cmd, args[0], subArgs);
            }
        }

        return Collections.emptyList();
    }

    /** Drops a plugin's subcommands when it disables, so /bgs never calls into an unloaded plugin. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPluginDisable(PluginDisableEvent event) {
        Plugin plugin = event.getPlugin();
        subcommands.values().removeIf(sub -> Objects.equals(sub.plugin(), plugin));
    }

    private List<String> labels() {
        List<String> labels = new ArrayList<>(subcommands.keySet());
        Collections.sort(labels);
        return labels;
    }

    /** The plugin whose class loader defined {@code executor}'s class, or null outside a plugin. */
    private static Plugin providingPlugin(Object executor) {
        try {
            return JavaPlugin.getProvidingPlugin(executor.getClass());
        } catch (RuntimeException e) {
            return null;
        }
    }
}
