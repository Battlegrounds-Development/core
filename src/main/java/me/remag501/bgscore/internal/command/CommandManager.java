package me.remag501.bgscore.internal.command;

import me.remag501.bgscore.api.command.CommandService;
import org.bukkit.command.*;
import java.util.*;

public class CommandManager implements CommandService, CommandExecutor, TabCompleter {
    private final Map<String, CommandExecutor> subcommands = new HashMap<>();

    public void registerSubcommand(String label, CommandExecutor executor) {
        subcommands.put(label.toLowerCase(), executor);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage("§e[BGS] Running Core v1.0. Use /bgs help.");
            return true;
        }

        CommandExecutor sub = subcommands.get(args[0].toLowerCase());
        if (sub != null) {
            // Remove the first arg ("item") so the sub-plugin only sees what comes after
            String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
            return sub.onCommand(sender, cmd, args[0], subArgs);
        }

        sender.sendMessage("§cUnknown subcommand. Options: " + subcommands.keySet());
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        // If they just typed "/bgs ", show them all registered subcommands
        if (args.length == 1) {
            return new ArrayList<>(subcommands.keySet());
        }

        // If they typed "/bgs item ", try to get tab completions from the ItemsBGS plugin
        if (args.length > 1) {
            CommandExecutor sub = subcommands.get(args[0].toLowerCase());
            if (sub instanceof TabCompleter completer) {
                String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
                return completer.onTabComplete(sender, cmd, args[0], subArgs);
            }
        }

        return Collections.emptyList();
    }
}