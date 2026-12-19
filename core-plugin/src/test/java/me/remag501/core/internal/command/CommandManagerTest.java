package me.remag501.core.internal.command;

import org.bukkit.command.CommandExecutor;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandManagerTest {

    private static final CommandExecutor NOOP = (sender, command, label, args) -> true;

    private ServerMock server;
    private CommandManager commands;
    private PlayerMock player;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        commands = new CommandManager("1.2.3");
        server.getPluginManager().registerEvents(commands, MockBukkit.createMockPlugin());
        player = server.addPlayer();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void bareCommandShowsTheRealVersion() {
        commands.onCommand(player, null, "bgs", new String[0]);

        String message = player.nextMessage();
        assertTrue(message.contains("v1.2.3"), message);
    }

    @Test
    void tabCompletionFiltersByWhatWasTyped() {
        commands.registerSubcommand("perk", NOOP);
        commands.registerSubcommand("armor", NOOP);
        commands.registerSubcommand("adventure", NOOP);

        assertEquals(List.of("adventure", "armor"), commands.onTabComplete(player, null, "bgs", new String[]{"a"}));
        assertEquals(List.of("adventure", "armor", "perk"), commands.onTabComplete(player, null, "bgs", new String[]{""}));
    }

    @Test
    void disablingAPluginRemovesItsSubcommands() {
        Plugin kept = MockBukkit.createMockPlugin("Kept");
        Plugin disabled = MockBukkit.createMockPlugin("Disabled");
        commands.registerSubcommand("perk", NOOP, kept);
        commands.registerSubcommand("armor", NOOP, disabled);

        server.getPluginManager().disablePlugin(disabled);

        assertEquals(List.of("perk"), commands.onTabComplete(player, null, "bgs", new String[]{""}));
    }
}
