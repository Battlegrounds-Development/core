package me.remag501.core.internal.command;

import me.remag501.core.api.command.CommandService;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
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
import java.util.logging.Logger;

/**
 * Runs {@code /bgs <sub>}. Each subcommand is another plugin's command executor, and it is guarded by the
 * permission of that plugin's own command (plugin.yml {@code commands.<name>.permission}), exactly as Bukkit
 * guards {@code /<name>}.
 */
public class CommandManager implements CommandService, CommandExecutor, TabCompleter, Listener {

    private record Subcommand(String label, CommandExecutor executor, Plugin plugin) { }

    private final Map<String, Subcommand> subcommands = new ConcurrentHashMap<>();
    private final String version;
    private final Logger logger;

    /**
     * @param version the running BGSCore version, shown by a bare {@code /bgs}
     */
    public CommandManager(String version) {
        this(version, Logger.getLogger(CommandManager.class.getName()));
    }

    /**
     * @param version the running BGSCore version, shown by a bare {@code /bgs}
     * @param logger  where to warn about subcommands that have no permission
     */
    public CommandManager(String version, Logger logger) {
        this.version = version;
        this.logger = logger;
    }

    public void registerSubcommand(String label, CommandExecutor executor) {
        registerSubcommand(label, executor, providingPlugin(executor));
    }

    void registerSubcommand(String label, CommandExecutor executor, Plugin plugin) {
        Subcommand sub = new Subcommand(label.toLowerCase(), executor, plugin);
        subcommands.put(sub.label(), sub);

        PluginCommand owning = owningCommand(sub);
        if (owning == null || owning.getPermission() == null) {
            logger.warning("/bgs " + sub.label() + " has no permission"
                    + (owning == null ? " (no plugin command found for its executor)" : " (/" + owning.getName() + " declares none)")
                    + "; every player can run it.");
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage("§e[BGS] Running Core v" + version + ". Subcommands: " + labels(sender));
            return true;
        }

        Subcommand sub = subcommands.get(args[0].toLowerCase());
        if (sub != null) {
            PluginCommand owning = owningCommand(sub);
            if (owning != null && !owning.testPermission(sender)) {
                return true; // testPermission already sent the command's permission message
            }
            // Remove the first arg ("item") so the sub-plugin only sees what comes after
            String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
            return sub.executor().onCommand(sender, cmd, args[0], subArgs);
        }

        sender.sendMessage("§cUnknown subcommand. Options: " + labels(sender));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        // If they are typing "/bgs <sub>", suggest the registered subcommands that match
        if (args.length == 1) {
            return StringUtil.copyPartialMatches(args[0], labels(sender), new ArrayList<>());
        }

        // If they typed "/bgs item ", try to get tab completions from the ItemsBGS plugin
        if (args.length > 1) {
            Subcommand sub = subcommands.get(args[0].toLowerCase());
            if (sub != null && mayRun(sender, sub) && sub.executor() instanceof TabCompleter completer) {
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

    /** The sorted labels of the subcommands {@code sender} may run. */
    private List<String> labels(CommandSender sender) {
        return subcommands.values().stream()
                .filter(sub -> mayRun(sender, sub))
                .map(Subcommand::label)
                .sorted()
                .toList();
    }

    private boolean mayRun(CommandSender sender, Subcommand sub) {
        PluginCommand owning = owningCommand(sub);
        return owning == null || owning.testPermissionSilent(sender);
    }

    /**
     * The plugin command {@code sub} stands for: the owning plugin's command whose executor is the registered
     * executor, else the owning plugin's command named like the label. When the owning plugin is unknown, every
     * enabled plugin is searched. Resolved on each use, so it follows a later {@code setExecutor}.
     */
    private static PluginCommand owningCommand(Subcommand sub) {
        List<Plugin> plugins = sub.plugin() != null
                ? List.of(sub.plugin())
                : Arrays.asList(Bukkit.getPluginManager().getPlugins());

        for (Plugin plugin : plugins) {
            for (PluginCommand command : commandsOf(plugin)) {
                if (command.getExecutor() == sub.executor()) {
                    return command;
                }
            }
        }
        for (Plugin plugin : plugins) {
            for (PluginCommand command : commandsOf(plugin)) {
                if (command.getName().equalsIgnoreCase(sub.label())) {
                    return command;
                }
            }
        }
        return null;
    }

    @SuppressWarnings("deprecation") // PluginMeta has no command list; the description is the only source.
    private static List<PluginCommand> commandsOf(Plugin plugin) {
        if (!(plugin instanceof JavaPlugin javaPlugin) || plugin.getDescription().getCommands() == null) {
            return List.of();
        }
        List<PluginCommand> commands = new ArrayList<>();
        for (String name : plugin.getDescription().getCommands().keySet()) {
            PluginCommand command = javaPlugin.getCommand(name);
            if (command != null) {
                commands.add(command);
            }
        }
        return commands;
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
