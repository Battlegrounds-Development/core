package me.remag501.core.internal.command;

import me.remag501.core.api.command.CommandService;
import org.bukkit.command.*;
import java.util.*;

public class CommandManager implements CommandService, CommandExecutor, TabCompleter {
    private final Map<String, CommandExecutor> subcommands = new HashMap<>();
    private final Map<String, String> permissions = new HashMap<>();
    private final String coreVersion;

    public CommandManager(String coreVersion) {
        this.coreVersion = coreVersion;
    }

    @Override
    public void registerSubcommand(String label, CommandExecutor executor) {
        registerSubcommand(label, executor, null);
    }

    /**
     * Registers a subcommand that only senders with {@code permission} can run or see in tab
     * completion. Core's own commands use this; other plugins go through {@link CommandService}.
     */
    public void registerSubcommand(String label, CommandExecutor executor, String permission) {
        String key = label.toLowerCase(Locale.ROOT);
        subcommands.put(key, executor);
        if (permission == null || permission.isBlank()) {
            permissions.remove(key);
        } else {
            permissions.put(key, permission);
        }
    }

    private boolean allowed(CommandSender sender, String key) {
        String perm = permissions.get(key);
        return perm == null || sender.hasPermission(perm);
    }

    private List<String> visible(CommandSender sender) {
        List<String> out = new ArrayList<>();
        for (String key : subcommands.keySet()) {
            if (allowed(sender, key)) {
                out.add(key);
            }
        }
        Collections.sort(out);
        return out;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage("§e[BGS] Running BGSCore " + coreVersion + ". Subcommands: " + visible(sender));
            return true;
        }

        String key = args[0].toLowerCase(Locale.ROOT);
        CommandExecutor sub = subcommands.get(key);
        if (sub != null) {
            if (!allowed(sender, key)) {
                sender.sendMessage("§cYou don't have permission to use /bgs " + key + ".");
                return true;
            }
            // Remove the first arg ("item") so the sub-plugin only sees what comes after
            String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
            return sub.onCommand(sender, cmd, args[0], subArgs);
        }

        sender.sendMessage("§cUnknown subcommand. Options: " + visible(sender));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        // If they just typed "/bgs ", show them the subcommands they may use
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return visible(sender).stream().filter(s -> s.startsWith(prefix)).toList();
        }

        // If they typed "/bgs item ", try to get tab completions from the ItemsBGS plugin
        if (args.length > 1) {
            String key = args[0].toLowerCase(Locale.ROOT);
            CommandExecutor sub = subcommands.get(key);
            if (sub instanceof TabCompleter completer && allowed(sender, key)) {
                String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
                return completer.onTabComplete(sender, cmd, args[0], subArgs);
            }
        }

        return Collections.emptyList();
    }
}
