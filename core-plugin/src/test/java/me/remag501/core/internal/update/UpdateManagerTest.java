package me.remag501.core.internal.update;

import me.remag501.core.internal.ability.AbilityManager;
import me.remag501.core.internal.task.HeartbeatService;
import me.remag501.core.internal.task.TaskManager;
import me.remag501.core.internal.task.TaskRegistry;
import me.remag501.core.internal.update.command.StatusCommand;
import me.remag501.core.internal.update.command.UpdateCommand;
import me.remag501.core.internal.update.command.VersionsCommand;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.event.player.PlayerJoinEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.plugin.PluginMock;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpdateManagerTest {

    private static final Command BGS = new Command("bgs") {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            return true;
        }
    };

    private ServerMock server;
    private UpdateManager manager;
    private TaskManager tasks;

    private static ReleaseInfo release(String version) {
        Version v = Version.parse(version).orElseThrow();
        return new ReleaseInfo(v, v.tag(), Instant.EPOCH, "https://example/" + v.tag(),
                Optional.of(new ReleaseInfo.Asset("BGSArmor-" + v + ".jar", "https://example/" + v + ".jar", 1, "ab")));
    }

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        // A plugin named like a BGS plugin, so the registry finds it.
        MockBukkit.createMockPlugin("BGSArmor", "1.3.0");
        PluginMock core = MockBukkit.createMockPlugin("BGSCore", "1.0.0");
        UpdaterConfig cfg = new UpdaterConfig(true, false, 0, true, UpdaterConfig.Channel.RELEASE,
                Map.of(), Map.of(), Map.of());
        // Core's task system, as CorePlugin wires it: the heartbeat runs every tick.
        TaskRegistry registry = new TaskRegistry();
        HeartbeatService heartbeat = new HeartbeatService(new AbilityManager(), registry);
        heartbeat.runTaskTimer(core, 0L, 1L);
        tasks = new TaskManager(heartbeat, registry);
        manager = new UpdateManager(core.getLogger(), tasks, server.getPluginManager(), cfg, repo -> switch (repo) {
            case "armor" -> List.of(release("1.4.0-rc.1"), release("1.3.1"), release("1.3.0"));
            case "core" -> List.of(release("1.0.0"));
            default -> List.of();
        });
        manager.start();
        // CorePlugin registers this in onEnable; the mock plugin needs it done here.
        server.getPluginManager().registerEvents(new UpdateListener(manager), core);
    }

    @AfterEach
    void tearDown() {
        tasks.shutdown();
        MockBukkit.unmock();
    }

    private void runCheck() {
        manager.checkNow(r -> { });
        settle();
    }

    /** Waits for the background check, then lets the heartbeat hand the result to the main thread. */
    private void settle() {
        long deadline = System.currentTimeMillis() + 10_000;
        while (manager.busy() && System.currentTimeMillis() < deadline) {
            Thread.onSpinWait();
        }
        server.getScheduler().performTicks(2);
    }

    private static List<String> drain(PlayerMock p) {
        List<String> out = new ArrayList<>();
        Component c;
        while ((c = p.nextComponentMessage()) != null) {
            out.add(PlainTextComponentSerializer.plainText().serialize(c));
        }
        return out;
    }

    @Test
    void checkFindsTheUpdateAndAdminsAreToldOnJoin() {
        runCheck();
        assertEquals(1, manager.lastReport().orElseThrow().actionable().size());

        PlayerMock admin = server.addPlayer();
        PlayerMock player = server.addPlayer();
        // Ops are ops when they join on a real server; MockBukkit can only set it after adding, so join again.
        admin.setOp(true);
        drain(admin);
        drain(player);
        server.getPluginManager().callEvent(new PlayerJoinEvent(admin, Component.empty()));
        server.getPluginManager().callEvent(new PlayerJoinEvent(player, Component.empty()));
        server.getScheduler().performTicks(80);
        List<String> adminMsgs = drain(admin);
        assertTrue(adminMsgs.stream().anyMatch(m -> m.contains("1 plugin update available") && m.contains("BGSArmor 1.3.1")),
                adminMsgs.toString());
        assertTrue(drain(player).stream().noneMatch(m -> m.contains("update available")));
    }

    @Test
    void statusVersionsAndManualUpdateCommands() {
        runCheck();
        PlayerMock admin = server.addPlayer();
        admin.setOp(true);

        new StatusCommand(manager).onCommand(admin, BGS, "status", new String[0]);
        List<String> status = drain(admin);
        assertTrue(status.stream().anyMatch(m -> m.contains("BGSArmor 1.3.0") && m.contains("1.3.1 available")),
                status.toString());
        assertTrue(status.stream().anyMatch(m -> m.contains("BGSCore 1.0.0") && m.contains("up to date")));

        new VersionsCommand(manager).onCommand(admin, BGS, "versions", new String[] {"armor"});
        List<String> versions = drain(admin);
        assertTrue(versions.stream().anyMatch(m -> m.contains("1.3.0") && m.contains("installed")), versions.toString());
        assertTrue(versions.stream().anyMatch(m -> m.contains("1.4.0-rc.1") && m.contains("rc")));

        var update = new UpdateCommand(manager);
        update.onCommand(admin, BGS, "update", new String[] {"armor"});
        assertTrue(drain(admin).stream().anyMatch(m -> m.contains("BGSArmor-1.3.1.jar")));
        update.onCommand(admin, BGS, "update", new String[] {"armor", "1.4.0-rc.1"});
        assertTrue(drain(admin).stream().anyMatch(m -> m.contains("BGSArmor-1.4.0-rc.1.jar")));
        update.onCommand(admin, BGS, "update", new String[] {"armor", "9.9.9"});
        assertTrue(drain(admin).stream().anyMatch(m -> m.contains("No release 9.9.9")));
        update.onCommand(admin, BGS, "update", new String[] {"core"});
        assertTrue(drain(admin).stream().anyMatch(m -> m.contains("already up to date")));
        update.onCommand(admin, BGS, "update", new String[] {"nope"});
        assertTrue(drain(admin).stream().anyMatch(m -> m.contains("Unknown BGS plugin")));
        update.onCommand(admin, BGS, "update", new String[] {"all"});
        assertTrue(drain(admin).stream().anyMatch(m -> m.contains("BGSArmor-1.3.1.jar")));

        assertEquals(List.of("armor"), update.onTabComplete(admin, BGS, "update", new String[] {"ar"}));
        assertTrue(update.onTabComplete(admin, BGS, "update", new String[] {"armor", "1.4"}).contains("1.4.0-rc.1"));
    }

    @Test
    void consoleSummaryNamesEachUpdate() {
        runCheck();
        List<String> lines = UpdateMessageUtil.consoleSummary(manager.lastReport().orElseThrow());
        assertTrue(lines.get(0).startsWith("Updates available (1 of 2 plugins)"), lines.toString());
        assertTrue(lines.get(1).contains("BGSArmor") && lines.get(1).contains("1.3.0 -> 1.3.1"));
    }
}
