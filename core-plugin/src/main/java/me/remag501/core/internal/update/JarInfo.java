package me.remag501.core.internal.update;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;

/** The parts of a plugin jar's {@code plugin.yml} the updater checks before staging it. */
record JarInfo(String name, String version) {

    static JarInfo read(Path jar) throws IOException {
        try (JarFile file = new JarFile(jar.toFile())) {
            ZipEntry entry = file.getEntry("plugin.yml");
            if (entry == null) {
                entry = file.getEntry("paper-plugin.yml");
            }
            if (entry == null) {
                throw new IOException("not a plugin jar (no plugin.yml)");
            }
            try (Reader reader = new InputStreamReader(file.getInputStream(entry), StandardCharsets.UTF_8)) {
                YamlConfiguration yml = YamlConfiguration.loadConfiguration(reader);
                String name = yml.getString("name");
                String version = yml.getString("version");
                if (name == null || version == null) {
                    throw new IOException("plugin.yml has no name or version");
                }
                return new JarInfo(name, version);
            }
        } catch (java.util.zip.ZipException e) {
            throw new IOException("not a valid jar file", e);
        }
    }
}
