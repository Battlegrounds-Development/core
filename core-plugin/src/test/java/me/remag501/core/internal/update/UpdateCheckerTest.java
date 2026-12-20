package me.remag501.core.internal.update;

import me.remag501.core.internal.update.BgsPluginRegistry.BgsPlugin;
import me.remag501.core.internal.update.UpdateChecker.PluginStatus;
import me.remag501.core.internal.update.UpdateChecker.State;
import me.remag501.core.internal.update.UpdaterConfig.Channel;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpdateCheckerTest {

    private static ReleaseInfo release(String version) {
        Version v = Version.parse(version).orElseThrow();
        return new ReleaseInfo(v, v.tag(), Instant.EPOCH, "https://example/" + v.tag(),
                Optional.of(new ReleaseInfo.Asset("X-" + v + ".jar", "https://example/x.jar", 1, "ab")));
    }

    private static final List<ReleaseInfo> ARMOR = List.of(
            release("2.0.0"), release("1.4.0-rc.1"), release("1.3.1"), release("1.3.0"));

    private static BgsPlugin plugin(String repo, String version) {
        return new BgsPlugin("BGS" + repo, repo, version, Version.parse(version));
    }

    private static UpdaterConfig config(Map<String, Channel> channels, Map<String, String> pins) {
        return new UpdaterConfig(true, true, 6, true, Channel.RELEASE, channels, pins, Map.of());
    }

    private final UpdateChecker checker = new UpdateChecker(repo -> {
        if (repo.equals("broken")) {
            throw new GitHubClient.LookupException("can't reach GitHub", false);
        }
        return repo.equals("armor") ? ARMOR : List.of();
    });

    private PluginStatus check(String version, UpdaterConfig config) {
        return checker.checkOne(plugin("armor", version), config, 1);
    }

    @Test
    void offersNewestReleaseOnSameMajorOnly() {
        PluginStatus s = check("1.3.0", config(Map.of(), Map.of()));
        assertEquals(State.UPDATE_AVAILABLE, s.state());
        assertEquals("1.3.1", s.target().orElseThrow().version().toString(), "2.0.0 is another major; rc not on release");
        assertTrue(s.actionable());
        assertFalse(s.releases().stream().anyMatch(r -> r.version().major() == 2));
    }

    @Test
    void upToDateAndAhead() {
        assertEquals(State.UP_TO_DATE, check("1.3.1", config(Map.of(), Map.of())).state());
        assertEquals(State.AHEAD, check("1.3.1-4-gabcdef0-SNAPSHOT", config(Map.of(), Map.of())).state());
        assertEquals(State.AHEAD, check("1.4.0-rc.1", config(Map.of(), Map.of())).state(),
                "an RC installed on the release channel is ahead, not outdated");
    }

    @Test
    void rcChannelIncludesReleaseCandidates() {
        PluginStatus s = check("1.3.1", config(Map.of("armor", Channel.RC), Map.of()));
        assertEquals(State.UPDATE_AVAILABLE, s.state());
        assertEquals("1.4.0-rc.1", s.target().orElseThrow().version().toString());
    }

    @Test
    void pinsHoldAPluginAndSayWhetherThePinIsInstalled() {
        PluginStatus held = check("1.3.0", config(Map.of(), Map.of("armor", "1.3.0")));
        assertEquals(State.PINNED, held.state());
        assertTrue(held.pinMatches());
        assertFalse(held.actionable(), "a satisfied pin is never reported as an update");

        PluginStatus toInstall = check("1.3.1", config(Map.of(), Map.of("armor", "1.4.0-rc.1")));
        assertFalse(toInstall.pinMatches());
        assertTrue(toInstall.actionable(), "pinned version isn't installed yet");

        PluginStatus missing = check("1.3.1", config(Map.of(), Map.of("armor", "1.9.9")));
        assertFalse(missing.actionable());
        assertTrue(missing.error().contains("1.9.9"));
    }

    @Test
    void errorsNoReleasesAndUnknownVersions() {
        UpdaterConfig cfg = config(Map.of(), Map.of());
        assertEquals(State.ERROR, checker.checkOne(plugin("broken", "1.0.0"), cfg, 1).state());
        assertEquals(State.NO_RELEASES, checker.checkOne(plugin("perks", "1.0.0"), cfg, 1).state());
        assertEquals(State.UNKNOWN_VERSION, check("custom-build", cfg).state());
    }

    @Test
    void coreMajorDecidesWhichReleasesCount() {
        UpdateChecker.Report report = checker.check(
                List.of(plugin("core", "2.0.0"), plugin("armor", "1.3.0")), config(Map.of(), Map.of()));
        PluginStatus armor = report.plugins().get(1);
        assertEquals("2.0.0", armor.target().orElseThrow().version().toString(),
                "with BGSCore 2.x installed, armor follows major 2");
    }
}
