package me.remag501.core.internal.update;

import me.remag501.core.internal.update.Installer.InstallException;
import me.remag501.core.internal.update.StagingArea.Staged;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstallerTest {

    @TempDir
    Path server;
    private Path plugins;
    private Path data;
    private TestJars github;
    private Installer installer;

    @BeforeEach
    void setUp() throws IOException {
        plugins = Files.createDirectories(server.resolve("plugins"));
        data = Files.createDirectories(plugins.resolve("BGSCore"));
        github = new TestJars();
        installer = new Installer(new Downloader(github.orgPrefix(), "test"), new StagingArea(data));
    }

    @AfterEach
    void tearDown() {
        github.close();
    }

    private StagingArea area() {
        return installer.area();
    }

    private List<String> files(Path dir) throws IOException {
        try (var s = Files.list(dir)) {
            return s.filter(Files::isRegularFile).map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    void stagesAVerifiedJarAndSwapsItInWithABackup() throws Exception {
        Path old = TestJars.write(plugins, "BGSArmor-1.3.0.jar", TestJars.pluginJar("BGSArmor", "1.3.0"));
        byte[] next = TestJars.pluginJar("BGSArmor", "1.3.1");
        ReleaseInfo r = github.release("armor", "1.3.1", "BGSArmor-1.3.1.jar", next);

        Staged s = installer.stage("BGSArmor", "armor", "1.3.0", r, "Admin");
        assertEquals("update", s.kind());
        assertEquals(TestJars.sha256(next), s.sha256());
        assertEquals(List.of("BGSArmor-1.3.0.jar"), files(plugins), "nothing in plugins/ changes before the stop");
        assertEquals(Optional.of(s), area().get("BGSArmor"));

        List<String> log = area().apply(Map.of("BGSArmor", old), plugins, plugins.resolve("update"), 3);
        assertEquals(1, log.size());
        assertTrue(log.get(0).startsWith("Updated BGSArmor 1.3.0 -> 1.3.1"), log.toString());
        assertEquals(List.of("BGSArmor-1.3.1.jar"), files(plugins));
        assertArrayEquals(next, Files.readAllBytes(plugins.resolve("BGSArmor-1.3.1.jar")));
        assertEquals(List.of("BGSArmor-1.3.0.jar"), files(data.resolve("backups/BGSArmor")));
        assertTrue(area().list().isEmpty());
    }

    @Test
    void refusesBadDownloads() throws Exception {
        byte[] jar = TestJars.pluginJar("BGSArmor", "1.3.1");

        InstallException mismatch = assertThrows(InstallException.class, () -> installer.stage("BGSArmor", "armor",
                "1.3.0", github.release("armor", "1.3.1", "BGSArmor-1.3.1.jar", jar, "0".repeat(64)), "a"));
        assertTrue(mismatch.getMessage().contains("checksum mismatch"), mismatch.getMessage());

        InstallException noSum = assertThrows(InstallException.class, () -> installer.stage("BGSArmor", "armor",
                "1.3.0", github.release("armor", "1.3.1", "BGSArmor-1.3.1.jar", jar, ""), "a"));
        assertTrue(noSum.getMessage().contains("no checksum"), noSum.getMessage());

        InstallException wrongPlugin = assertThrows(InstallException.class, () -> installer.stage("BGSArmor", "armor",
                "1.3.0", github.release("armor", "1.3.1", "BGSArmor-1.3.1.jar", TestJars.pluginJar("BGSPerks", "1.3.1")),
                "a"));
        assertTrue(wrongPlugin.getMessage().contains("is BGSPerks, not BGSArmor"), wrongPlugin.getMessage());

        InstallException wrongVersion = assertThrows(InstallException.class, () -> installer.stage("BGSArmor", "armor",
                "1.3.0", github.release("armor", "1.3.1", "BGSArmor-1.3.1.jar", TestJars.pluginJar("BGSArmor", "1.3.0")),
                "a"));
        assertTrue(wrongVersion.getMessage().contains("says version 1.3.0"), wrongVersion.getMessage());

        Installer strict = new Installer(new Downloader("https://github.com/Battlegrounds-Development/", "t"), area());
        InstallException offSite = assertThrows(InstallException.class, () -> strict.stage("BGSArmor", "armor",
                "1.3.0", github.release("armor", "1.3.1", "BGSArmor-1.3.1.jar", jar), "a"));
        assertTrue(offSite.getMessage().startsWith("refusing to download"), offSite.getMessage());

        assertTrue(area().list().isEmpty(), "nothing was staged");
        try (var tmp = Files.list(data.resolve("updates/tmp"))) {
            assertEquals(0, tmp.count(), "failed downloads leave nothing behind");
        }
    }

    @Test
    void cancelUnstages() throws Exception {
        installer.stage("BGSArmor", "armor", "1.3.0",
                github.release("armor", "1.3.1", "BGSArmor-1.3.1.jar", TestJars.pluginJar("BGSArmor", "1.3.1")), "a");
        assertTrue(area().cancel("BGSArmor"));
        assertFalse(area().cancel("BGSArmor"));
        assertTrue(area().list().isEmpty());
    }

    @Test
    void rollbackStagesThePreviousJarFromBackups() throws Exception {
        Path old = TestJars.write(plugins, "BGSArmor-1.3.0.jar", TestJars.pluginJar("BGSArmor", "1.3.0"));
        InstallException none = assertThrows(InstallException.class,
                () -> installer.stageRollback("BGSArmor", "armor", "1.3.0", "a"));
        assertTrue(none.getMessage().contains("no backups"));

        installer.stage("BGSArmor", "armor", "1.3.0",
                github.release("armor", "1.3.1", "BGSArmor-1.3.1.jar", TestJars.pluginJar("BGSArmor", "1.3.1")), "a");
        area().apply(Map.of("BGSArmor", old), plugins, null, 3);

        Staged back = installer.stageRollback("BGSArmor", "armor", "1.3.1", "a");
        assertEquals("rollback", back.kind());
        assertEquals("1.3.0", back.to());
        area().apply(Map.of("BGSArmor", plugins.resolve("BGSArmor-1.3.1.jar")), plugins, null, 3);
        assertEquals(List.of("BGSArmor-1.3.0.jar"), files(plugins));
        assertEquals(List.of("BGSArmor-1.3.0.jar", "BGSArmor-1.3.1.jar"), files(data.resolve("backups/BGSArmor")));
    }

    @Test
    void keepsOnlyTheNewestBackups() throws Exception {
        Path current = TestJars.write(plugins, "BGSArmor-1.0.0.jar", TestJars.pluginJar("BGSArmor", "1.0.0"));
        String[] versions = {"1.1.0", "1.2.0", "1.3.0"};
        for (String v : versions) {
            installer.stage("BGSArmor", "armor", "x",
                    github.release("armor", v, "BGSArmor-" + v + ".jar", TestJars.pluginJar("BGSArmor", v)), "a");
            area().apply(Map.of("BGSArmor", current), plugins, null, 2);
            current = plugins.resolve("BGSArmor-" + v + ".jar");
            Thread.sleep(20); // distinct modification times
        }
        assertEquals(List.of("BGSArmor-1.1.0.jar", "BGSArmor-1.2.0.jar"), files(data.resolve("backups/BGSArmor")));
    }

    @Test
    void lockedJarFallsBackToTheServerUpdateFolderAndCoreGoesLast() throws Exception {
        // A non-empty directory can't be deleted: stands in for a jar Windows keeps locked.
        Path locked = Files.createDirectories(plugins.resolve("BGSArmor-1.3.0.jar"));
        Files.writeString(locked.resolve("x"), "x");
        Path core = TestJars.write(plugins, "BGSCore-1.0.0.jar", TestJars.pluginJar("BGSCore", "1.0.0"));
        installer.stage("BGSCore", "core", "1.0.0",
                github.release("core", "1.1.0", "BGSCore-1.1.0.jar", TestJars.pluginJar("BGSCore", "1.1.0")), "a");
        installer.stage("BGSArmor", "armor", "1.3.0",
                github.release("armor", "1.3.1", "BGSArmor-1.3.1.jar", TestJars.pluginJar("BGSArmor", "1.3.1")), "a");

        List<String> log = area().apply(Map.of("BGSArmor", locked, "BGSCore", core), plugins,
                plugins.resolve("update"), 3);
        assertTrue(log.get(0).contains("BGSArmor") && log.get(0).contains("update folder"), log.toString());
        assertTrue(log.get(1).startsWith("Updated BGSCore"), "core is applied last: " + log);
        assertTrue(Files.isRegularFile(plugins.resolve("update/BGSArmor-1.3.0.jar")),
                "Paper swaps plugins/update/<same name> in at the next start");
        assertTrue(Files.exists(plugins.resolve("BGSCore-1.1.0.jar")));
    }

    @Test
    void newInstallHasNoOldJar() throws Exception {
        Staged s = installer.stage("BGSPerks", "perks", null,
                github.release("perks", "1.3.0", "BGSPerks-1.3.0.jar", TestJars.pluginJar("BGSPerks", "1.3.0")), "a");
        assertEquals("install", s.kind());
        List<String> log = area().apply(Map.of(), plugins, null, 3);
        assertTrue(log.get(0).startsWith("Installed BGSPerks 1.3.0"), log.toString());
        assertEquals(List.of("BGSPerks-1.3.0.jar"), files(plugins));
    }
}
