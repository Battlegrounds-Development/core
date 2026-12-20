package me.remag501.core.internal.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.plugin.InvalidDescriptionException;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code /bgs <sub>} must enforce the permission of the owning plugin's own command,
 * the same way Bukkit does for {@code /<command>}.
 */
class CommandManagerPermissionTest {

    // "guarded" has a permission (like /reputation -> reputation.use); "open" has none (like /adventure).
    private static final String PLUGIN_YML = """
            name: Owner
            version: '1'
            main: me.remag501.core.internal.command.SubcommandOwnerPlugin
            api-version: '1.21'
            commands:
              guarded:
                description: An admin command
                permission: owner.guarded
                permission-message: No permission for guarded.
              open:
                description: A command everyone may run
            permissions:
              owner.guarded:
                default: op
            """;

    private ServerMock server;
    private CommandManager commands;
    private SubcommandOwnerPlugin owner;
    private PlayerMock player;

    @BeforeEach
    void setUp() throws InvalidDescriptionException {
        server = MockBukkit.mock();
        commands = new CommandManager("1.2.3");
        owner = MockBukkit.loadWith(SubcommandOwnerPlugin.class,
                new PluginDescriptionFile(new StringReader(PLUGIN_YML)));
        player = server.addPlayer();
        player.setOp(false);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    /** Registers {@code executor} as the owner's {@code /command} and as {@code /bgs label}, like the BGS plugins do. */
    private void register(String command, String label, CommandExecutor executor) {
        owner.getCommand(command).setExecutor(executor);
        commands.registerSubcommand(label, executor, owner);
    }

    @Test
    void nonOpCannotRunASubcommandWhosePluginCommandHasAPermission() {
        Recorder executor = new Recorder();
        register("guarded", "admin", executor); // label differs from the command name, like "perk" -> /perks

        commands.onCommand(player, null, "bgs", new String[]{"admin", "set", "x"});

        assertTrue(executor.calls.isEmpty(), "executor ran for a player without owner.guarded");
        assertEquals("No permission for guarded.", player.nextMessage());
    }

    @Test
    void opCanRunTheSubcommand() {
        Recorder executor = new Recorder();
        register("guarded", "admin", executor);
        player.setOp(true);

        commands.onCommand(player, null, "bgs", new String[]{"admin", "set", "x"});

        assertEquals(List.of("admin set x"), executor.calls);
    }

    @Test
    void playerGrantedThePermissionCanRunTheSubcommand() {
        Recorder executor = new Recorder();
        register("guarded", "admin", executor);
        player.addAttachment(owner, "owner.guarded", true);

        commands.onCommand(player, null, "bgs", new String[]{"admin"});

        assertEquals(List.of("admin"), executor.calls);
    }

    @Test
    void consoleCanRunTheSubcommand() {
        Recorder executor = new Recorder();
        register("guarded", "admin", executor);

        commands.onCommand(server.getConsoleSender(), null, "bgs", new String[]{"admin", "set"});

        assertEquals(List.of("admin set"), executor.calls);
    }

    @Test
    void subcommandWhosePluginCommandHasNoPermissionIsOpenToEveryone() {
        Recorder executor = new Recorder();
        register("open", "open", executor);

        commands.onCommand(player, null, "bgs", new String[]{"open"});

        assertEquals(List.of("open"), executor.calls);
    }

    @Test
    void permissionIsFoundByLabelWhenNoCommandUsesTheExecutor() {
        Recorder executor = new Recorder();
        commands.registerSubcommand("guarded", executor, owner); // /guarded keeps its default executor

        commands.onCommand(player, null, "bgs", new String[]{"guarded"});

        assertTrue(executor.calls.isEmpty(), "executor ran for a player without owner.guarded");
    }

    @Test
    void permissionIsEnforcedWhenTheOwningPluginIsUnknown() {
        Recorder executor = new Recorder();
        owner.getCommand("guarded").setExecutor(executor);
        commands.registerSubcommand("admin", executor); // test classes have no providing plugin

        commands.onCommand(player, null, "bgs", new String[]{"admin"});

        assertTrue(executor.calls.isEmpty(), "executor ran for a player without owner.guarded");
    }

    @Test
    void tabCompletionHidesSubcommandsTheSenderCannotRun() {
        register("guarded", "admin", new Recorder());
        register("open", "open", new Recorder());

        assertEquals(List.of("open"), commands.onTabComplete(player, null, "bgs", new String[]{""}));
        assertEquals(List.of(), commands.onTabComplete(player, null, "bgs", new String[]{"admin", ""}));

        player.setOp(true);
        assertEquals(List.of("admin", "open"), commands.onTabComplete(player, null, "bgs", new String[]{""}));
        assertEquals(List.of("set"), commands.onTabComplete(player, null, "bgs", new String[]{"admin", ""}));
    }

    @Test
    void unknownSubcommandStillReportsOptions() {
        commands.onCommand(player, null, "bgs", new String[]{"nope"});

        assertFalse(player.nextMessage().isEmpty());
    }

    /** Records each call as "label args..." and completes with "set". */
    private static final class Recorder implements CommandExecutor, TabCompleter {
        private final List<String> calls = new ArrayList<>();

        @Override
        public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
            calls.add(args.length == 0 ? label : label + " " + String.join(" ", args));
            return true;
        }

        @Override
        public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
            return List.of("set");
        }
    }
}
