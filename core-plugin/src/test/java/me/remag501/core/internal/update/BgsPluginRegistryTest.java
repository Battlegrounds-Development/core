package me.remag501.core.internal.update;

import me.remag501.core.internal.update.BgsPluginRegistry.BgsPlugin;
import me.remag501.core.internal.update.BgsPluginRegistry.Installed;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BgsPluginRegistryTest {

    @Test
    void findsBgsPluginsByWebsiteOrKnownName() {
        BgsPluginRegistry registry = new BgsPluginRegistry();
        List<BgsPlugin> found = registry.resolve(List.of(
                new Installed("Oraxen", "1.205.0", "https://oraxen.com"),
                new Installed("BGSArmor", "1.3.0", null),
                new Installed("Renamed", "1.0.0", "https://github.com/Battlegrounds-Development/items/"),
                new Installed("BGSCore", "1.0.0", "https://github.com/Battlegrounds-Development/core"),
                new Installed("Lookalike", "1.0.0", "https://github.com/Someone-Else/armor")));

        assertEquals(List.of("core", "armor", "items"),
                found.stream().map(BgsPlugin::repo).toList(), "BGSCore first, then by name; non-BGS skipped");
    }

    @Test
    void findMatchesRepoOrPluginName() {
        List<BgsPlugin> plugins = new BgsPluginRegistry()
                .resolve(List.of(new Installed("BGSAdventure", "1.3.0", null)));
        assertTrue(BgsPluginRegistry.find(plugins, "adventure").isPresent());
        assertTrue(BgsPluginRegistry.find(plugins, "bgsadventure").isPresent());
        assertTrue(BgsPluginRegistry.find(plugins, "armor").isEmpty());
    }
}
