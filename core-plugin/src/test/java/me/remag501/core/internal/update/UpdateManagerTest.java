package me.remag501.core.internal.update;

import me.remag501.core.internal.ability.AbilityManager;
import me.remag501.core.internal.task.HeartbeatService;
import me.remag501.core.internal.task.TaskManager;
import me.remag501.core.internal.task.TaskRegistry;
import me.remag501.core.internal.update.command.InstallCommand;
import me.remag501.core.internal.update.command.PinCommand;
import me.remag501.core.internal.update.command.RollbackCommand;
import me.remag501.core.internal.update.command.UnpinCommand;
import me.remag501.core.internal.update.command.UpdateCommand;
import me.remag501.core.internal.update.command.VersionsCommand;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.player.PlayerJoinEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.plugin.PluginMock;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs the real /bgs update commands against a fake GitHub (MockBukkit server, local HTTP downloads). */
class UpdateManagerTest {

    private static final Command BGS = new Command("bgs") {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            return true;
        }
    };

    private ServerMock server;
    private PluginMock core;
    private TestJars github;
    private UpdateManager manager;
    private TaskManager tasks;

    @BeforeEach
    void setUp() throws IOException {
        server = MockBukkit.mock();
        github = new TestJars();
        // A plugin named like a BGS plugin, so the registry finds it.
        MockBukkit.createMockPlugin("BGSArmor", "1.3.0");
        core = MockBukkit.createMockPlugin("BGSCore", "1.0.0");
        List<ReleaseInfo> armor = List.of(
                github.release("armor", "1.4.0-rc.1", "BGSArmor-1.4.0-rc.1.jar", TestJars.pluginJar("BGSArmor", "1.4.0-rc.1")),
                github.release("armor", "1.3.1", "BGSArmor-1.3.1.jar", TestJars.pluginJar("BGSArmor", "1.3.1")),
                github.release("armor", "1.3.0", "BGSArmor-1.3.0.jar", TestJars.pluginJar("BGSArmor", "1.3.0")),
                github.release("armor", "1.2.0", "BGSArmor-1.2.0.jar", TestJars.pluginJar("BGSArmor", "1.2.0")));
        List<ReleaseInfo> coreReleases = List.of(
                github.release("core", "1.0.0", "BGSCore-1.0.0.jar", TestJars.pluginJar("BGSCore", "1.0.0")));
        List<ReleaseInfo> perks = List.of(
                github.release("perks", "1.4.0-rc.1", "BGSPerks-1.4.0-rc.1.jar",
                        TestJars.pluginJar("BGSPerks", "1.4.0-rc.1", "bgs-core-version: '1.2.0'\n")),
                github.release("perks", "1.3.0", "BGSPerks-1.3.0.jar", TestJars.pluginJar("BGSPerks", "1.3.0")));
        // Bukkit gives a plugin's config the jar's config.yml as defaults; the mock plugin needs it done here.
        try (Reader defaults = new InputStreamReader(
                UpdateManagerTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8)) {
            core.getConfig().setDefaults(YamlConfiguration.loadConfiguration(defaults));
        }
        // Core's task system, as CorePlugin wires it: the heartbeat runs every tick.
        TaskRegistry registry = new TaskRegistry();
        HeartbeatService heartbeat = new HeartbeatService(new AbilityManager(), registry);
        heartbeat.runTaskTimer(core, 0L, 1L);
        tasks = new TaskManager(heartbeat, registry);
        Path pluginsFolder = core.getDataFolder().toPath().toAbsolutePath().getParent();
        ServerHooks hooks = new ServerHooks(server.getPluginManager(), () -> false,
                pluginsFolder, pluginsFolder.resolve("update"));
        manager = new UpdateManager(core.getLogger(), tasks, hooks,
                new UpdaterSettings(core::getConfig, core::saveConfig), repo -> switch (repo) {
            case "armor" -> armor;
            case "core" -> coreReleases;
            case "perks" -> perks;
            default -> List.of();
        }, new Installer(new Downloader(github.orgPrefix(), "test"), new StagingArea(core.getDataFolder().toPath())));
        // No start(): each test runs its own check.
        // CorePlugin registers this in onEnable; the mock plugin needs it done here.
        server.getPluginManager().registerEvents(new UpdateListener(manager), core);
    }

    @AfterEach
    void tearDown() throws IOException {
        tasks.shutdown();
        github.close();
        for (StagingArea.Staged s : manager.area().list()) {
            manager.area().cancel(s.plugin());
        }
        MockBukkit.unmock();
    }

    /** Lets async work (checks, downloads) finish and its main-thread replies run. */
    private void settle() {
        long deadline = System.currentTimeMillis() + 15_000;
        do {
            server.getScheduler().performOneTick();
            if (manager.busy()) {
                try {
                    Thread.sleep(10);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        } while (manager.busy() && System.currentTimeMillis() < deadline);
        // The reply is handed back to the main thread at the next heartbeat tick.
        server.getScheduler().performTicks(2);
    }

    private void runCheck() {
        manager.checkNow(r -> { });
        settle();
    }

    private static List<String> drain(PlayerMock p) {
        List<String> out = new ArrayList<>();
        Component c;
        while ((c = p.nextComponentMessage()) != null) {
            out.add(PlainTextComponentSerializer.plainText().serialize(c));
        }
        return out;
    }

    private static boolean has(List<String> messages, String... parts) {
        return messages.stream().anyMatch(m -> {
            for (String part : parts) {
                if (!m.contains(part)) {
                    return false;
                }
            }
            return true;
        });
    }

    private PlayerMock op() {
        PlayerMock p = server.addPlayer();
        p.setOp(true);
        drain(p);
        return p;
    }

    private List<String> run(PlayerMock p, CommandExecutor cmd, String... args) {
        cmd.onCommand(p, BGS, "bgs", args);
        settle();
        return drain(p);
    }

    @Test
    void adminsAreToldOnJoinUntilTheUpdateIsStaged() {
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
        assertTrue(has(adminMsgs, "1 plugin update available", "BGSArmor 1.3.1", "[Update all]"), adminMsgs.toString());
        assertTrue(drain(player).stream().noneMatch(m -> m.contains("update available")));

        run(admin, new UpdateCommand(manager), "armor");
        server.getPluginManager().callEvent(new PlayerJoinEvent(admin, Component.empty()));
        server.getScheduler().performTicks(80);
        assertTrue(drain(admin).stream().noneMatch(m -> m.contains("update available")),
                "a staged update isn't announced again");
    }

    @Test
    void updateStagesThenCancel() {
        runCheck();
        PlayerMock admin = op();
        var update = new UpdateCommand(manager);

        List<String> status = run(admin, new UpdateCommand(manager));
        assertTrue(has(status, "BGSArmor 1.3.0", "1.3.1 available", "[Update]"), status.toString());
        assertTrue(has(status, "BGSCore 1.0.0", "up to date"));

        List<String> staged = run(admin, update, "armor");
        assertTrue(has(staged, "BGSArmor 1.3.1 staged", "sha256 verified"), staged.toString());
        assertTrue(has(staged, "Restart the server to apply"));
        assertEquals("1.3.1", manager.area().get("BGSArmor").orElseThrow().to());

        assertTrue(has(run(admin, new UpdateCommand(manager)), "1.3.1 staged"));
        assertTrue(has(run(admin, new VersionsCommand(manager), "armor"), "1.3.1", "staged"));
        assertTrue(has(run(admin, update, "armor"), "already staged"));
        assertTrue(has(run(admin, update, "all"), "Nothing new to stage"));

        assertTrue(has(run(admin, update, "cancel", "armor"), "Cancelled BGSArmor 1.3.1"));
        assertTrue(manager.area().list().isEmpty());
        assertTrue(has(run(admin, update, "cancel", "armor"), "Nothing staged"));
    }

    @Test
    void explicitVersionsRcAndDowngrades() {
        runCheck();
        PlayerMock admin = op();
        var update = new UpdateCommand(manager);

        assertTrue(has(run(admin, update, "armor", "1.4.0-rc.1"), "BGSArmor 1.4.0-rc.1 staged"));
        List<String> down = run(admin, update, "armor", "1.2.0");
        assertTrue(has(down, "Downgrading BGSArmor 1.3.0 -> 1.2.0"), down.toString());
        assertTrue(has(down, "BGSArmor 1.2.0 staged"));
        assertEquals("1.2.0", manager.area().get("BGSArmor").orElseThrow().to(), "re-staging replaces");

        assertTrue(has(run(admin, update, "armor", "9.9.9"), "No release 9.9.9"));
        assertTrue(has(run(admin, update, "armor", "1.3.0"), "already installed"));
        assertTrue(has(run(admin, update, "core"), "already up to date"));
        assertTrue(has(run(admin, update, "nope"), "Unknown BGS plugin"));
        assertTrue(has(run(admin, new RollbackCommand(manager), "armor"), "no backups"));
    }

    @Test
    void installNeedsItsOwnPermission() {
        runCheck();
        PlayerMock viewer = server.addPlayer();
        viewer.setOp(false);
        viewer.addAttachment(core, UpdateManager.PERMISSION, true);
        drain(viewer);
        var update = new UpdateCommand(manager);

        assertTrue(has(run(viewer, update), "BGSArmor"), "viewing is allowed");
        assertTrue(has(run(viewer, update, "armor"), "You need bgs.update.install"));
        assertTrue(manager.area().list().isEmpty());
        assertEquals(List.of("check"), update.onTabComplete(viewer, BGS, "bgs", new String[] {""}));
    }

    @Test
    void pinHoldsAPluginAndIsSavedToConfig() {
        runCheck();
        PlayerMock admin = op();

        assertTrue(has(run(admin, new PinCommand(manager), "armor"), "Pinned BGSArmor to 1.3.0"));
        assertEquals("1.3.0", core.getConfig().getString("updater.pins.armor"));
        settle();
        assertTrue(manager.lastReport().orElseThrow().actionable().isEmpty(), "pinned on the installed version");
        assertTrue(has(run(admin, new UpdateCommand(manager)), "pinned to 1.3.0"));

        assertTrue(has(run(admin, new PinCommand(manager), "armor", "1.2.0"), "isn't installed yet"));
        assertTrue(has(run(admin, new UpdateCommand(manager), "all"), "BGSArmor 1.2.0 staged"),
                "update all moves to the pinned version");

        assertTrue(has(run(admin, new UnpinCommand(manager), "armor"), "Unpinned BGSArmor"));
        assertNull(core.getConfig().getString("updater.pins.armor"));
        assertTrue(has(run(admin, new UnpinCommand(manager), "armor"), "isn't pinned"));
    }

    @Test
    void consoleSummaryNamesEachUpdate() {
        runCheck();
        List<String> lines = UpdateMessageUtil.consoleSummary(manager.lastReport().orElseThrow(), Map.of());
        assertTrue(lines.get(0).startsWith("Updates available (1 of 2 plugins)"), lines.toString());
        assertTrue(lines.get(1).contains("BGSArmor") && lines.get(1).contains("1.3.0 -> 1.3.1"));
    }

    @Test
    void installAddsAMissingBgsPlugin() {
        runCheck();
        PlayerMock admin = op();
        var install = new InstallCommand(manager);

        List<String> list = run(admin, install);
        assertTrue(has(list, "Not installed:", "[perks]", "[bunker]"), list.toString());
        assertTrue(list.stream().noneMatch(m -> m.contains("[armor]")), "armor is installed");

        List<String> staged = run(admin, install, "perks");
        assertTrue(has(staged, "Install of BGSPerks 1.3.0 staged"), staged.toString());
        assertEquals("install", manager.area().get("BGSPerks").orElseThrow().kind());
        List<String> status = run(admin, new UpdateCommand(manager));
        assertTrue(has(status, "BGSPerks not installed", "1.3.0 staged (install"), status.toString());

        assertTrue(has(run(admin, install, "armor"), "already installed"));
        assertTrue(has(run(admin, install, "bunker"), "no release"));
        assertTrue(has(run(admin, install, "nope"), "Unknown BGS plugin"));
    }

    @Test
    void explainsWhenANewerCoreIsNeeded() {
        runCheck();
        PlayerMock admin = op();
        List<String> out = run(admin, new InstallCommand(manager), "perks", "1.4.0-rc.1");
        assertTrue(has(out, "BGSPerks 1.4.0-rc.1 needs BGSCore 1.2.0 or newer; this server has 1.0.0", "[Update BGSCore]"),
                out.toString());
        assertTrue(manager.area().list().isEmpty());
    }
}
