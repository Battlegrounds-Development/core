package me.remag501.core.internal.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandManagerTest {

    private ServerMock server;
    private final Command bgs = new Command("bgs") {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            return true;
        }
    };
    private final AtomicInteger runs = new AtomicInteger();
    private final CommandExecutor counting = (sender, cmd, label, args) -> {
        runs.incrementAndGet();
        return true;
    };

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void permissionGatesRunAndTabCompletion() {
        CommandManager manager = new CommandManager("1.2.3");
        manager.registerSubcommand("update", counting, "bgs.update");
        manager.registerSubcommand("item", counting);

        PlayerMock player = server.addPlayer();
        player.setOp(false);
        manager.onCommand(player, bgs, "bgs", new String[] {"update"});
        assertEquals(0, runs.get(), "no permission -> not run");
        assertEquals(List.of("item"), manager.onTabComplete(player, bgs, "bgs", new String[] {""}));

        manager.onCommand(player, bgs, "bgs", new String[] {"item"});
        assertEquals(1, runs.get(), "subcommands without a permission stay open");

        player.setOp(true);
        manager.onCommand(player, bgs, "bgs", new String[] {"UPDATE"});
        assertEquals(2, runs.get());
        assertEquals(List.of("update"), manager.onTabComplete(player, bgs, "bgs", new String[] {"u"}));
    }

    @Test
    void rootCommandShowsRealVersion() {
        CommandManager manager = new CommandManager("1.2.3");
        PlayerMock player = server.addPlayer();
        manager.onCommand(player, bgs, "bgs", new String[0]);
        String msg = player.nextMessage();
        assertTrue(msg.contains("BGSCore 1.2.3"), msg);
        assertFalse(msg.contains("v1.0"));
    }
}
