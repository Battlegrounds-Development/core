package me.remag501.core.internal.update;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VersionTest {

    private static Version v(String s) {
        return Version.parse(s).orElseThrow(() -> new AssertionError("should parse: " + s));
    }

    @Test
    void parsesEveryFormatTheBuildProduces() {
        assertTrue(v("1.3.0").isFinalRelease());
        assertTrue(v("v1.3.0").isFinalRelease());
        assertTrue(v("1.4.0-rc.1").isReleaseCandidate());
        assertTrue(v("1.4.0-rc1").isReleaseCandidate());
        assertTrue(v("1.3.0-6-g459d690-SNAPSHOT").isDevBuild());
        assertTrue(v("1.3.0-dirty-SNAPSHOT").isDevBuild());
        assertTrue(v("0.0.0-g1eac117-dirty-SNAPSHOT").isDevBuild());
        assertEquals(1, v("1.3.0").major());
        assertEquals("v1.3.0", v("1.3.0").tag());
        assertEquals("v1.4.0-rc.1", v("v1.4.0-rc.1").tag());
    }

    @Test
    void rejectsNonVersions() {
        for (String s : new String[] {null, "", "v", "archive/v2.0.0", "1.3", "latest", "1.3.0-beta", "1.3.0 extra"}) {
            assertTrue(Version.parse(s).isEmpty(), "should not parse: " + s);
        }
    }

    @Test
    void ordersReleasesCandidatesAndDevBuilds() {
        List<Version> expected = List.of(
                v("1.3.0"),
                v("1.3.0-6-g459d690-SNAPSHOT"),
                v("1.4.0-rc.1"),
                v("1.4.0-rc.1-2-gabcdef0-SNAPSHOT"),
                v("1.4.0-rc.2"),
                v("1.4.0"),
                v("1.4.1"),
                v("1.10.0"),
                v("2.0.0"));
        List<Version> shuffled = new ArrayList<>(expected);
        Collections.reverse(shuffled);
        Collections.sort(shuffled);
        assertEquals(expected, shuffled);
    }

    @Test
    void sameVersionWithOrWithoutPrefixIsEqual() {
        assertEquals(v("1.3.0"), v("v1.3.0"));
        assertFalse(v("1.3.0").isNewerThan(v("v1.3.0")));
    }

    @Test
    void equalVersionsHaveEqualHashCodes() {
        assertEquals(v("1.3.0-dirty-SNAPSHOT"), v("1.3.0-SNAPSHOT"));
        assertEquals(v("1.3.0-dirty-SNAPSHOT").hashCode(), v("1.3.0-SNAPSHOT").hashCode());
        assertEquals(v("1.4.0-rc1").hashCode(), v("v1.4.0-rc.1").hashCode());
    }
}
