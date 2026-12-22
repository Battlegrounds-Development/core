package me.remag501.core.internal.update;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Staged updates and backups on disk, under {@code plugins/BGSCore/}:
 * <pre>
 *   updates/tmp/            downloads in progress (never read from)
 *   updates/staged/X.jar    verified jar waiting for the next restart, plus X.json describing it
 *   backups/X/              the jars that updates replaced, newest {@code keep} kept
 * </pre>
 * Nothing in {@code plugins/} changes until {@link #apply} runs while the server stops.
 */
public final class StagingArea {

    /** What is staged for one plugin. {@code kind} is update, rollback or install. */
    public record Staged(String plugin, String repo, String from, String to, String fileName, String sha256,
                  String kind, String stagedBy, String stagedAt) {
    }

    static final String CORE = "BGSCore";
    private static final Pattern SAFE_NAME = Pattern.compile("^[A-Za-z0-9_.+-]{1,128}$");
    private static final Pattern BACKUP_STAMP = Pattern.compile("^\\d{8}-\\d{6}-");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path tmp;
    private final Path staged;
    private final Path backups;

    public StagingArea(Path dataFolder) {
        this.tmp = dataFolder.resolve("updates").resolve("tmp");
        this.staged = dataFolder.resolve("updates").resolve("staged");
        this.backups = dataFolder.resolve("backups");
    }

    static boolean safeName(String s) {
        return s != null && SAFE_NAME.matcher(s).matches() && !s.startsWith(".");
    }

    Path newTempFile() throws IOException {
        Files.createDirectories(tmp);
        return Files.createTempFile(tmp, "download-", ".part");
    }

    /** Moves a verified jar into staging. Replaces anything already staged for that plugin. */
    void stage(Staged note, Path verifiedJar) throws IOException {
        if (!safeName(note.plugin()) || !safeName(note.fileName()) || !note.fileName().endsWith(".jar")) {
            throw new IOException("unsafe file name: " + note.plugin() + " / " + note.fileName());
        }
        Files.createDirectories(staged);
        Files.move(verifiedJar, staged.resolve(note.plugin() + ".jar"), StandardCopyOption.REPLACE_EXISTING);
        Files.writeString(staged.resolve(note.plugin() + ".json"), GSON.toJson(note), StandardCharsets.UTF_8);
    }

    List<Staged> list() {
        List<Staged> out = new ArrayList<>();
        if (!Files.isDirectory(staged)) {
            return out;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(staged, "*.json")) {
            for (Path f : files) {
                read(f).ifPresent(out::add);
            }
        } catch (IOException e) {
            return out;
        }
        out.sort(Comparator.comparing(Staged::plugin, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    Optional<Staged> get(String plugin) {
        if (!safeName(plugin)) {
            return Optional.empty();
        }
        return read(staged.resolve(plugin + ".json"));
    }

    private Optional<Staged> read(Path json) {
        try {
            Staged s = GSON.fromJson(Files.readString(json, StandardCharsets.UTF_8), Staged.class);
            if (s == null || !safeName(s.plugin()) || !Files.exists(staged.resolve(s.plugin() + ".jar"))) {
                return Optional.empty();
            }
            return Optional.of(s);
        } catch (IOException | JsonParseException e) {
            return Optional.empty();
        }
    }

    /** Un-stages a plugin. Returns whether anything was staged. */
    boolean cancel(String plugin) throws IOException {
        if (!safeName(plugin)) {
            return false;
        }
        boolean jar = Files.deleteIfExists(staged.resolve(plugin + ".jar"));
        boolean json = Files.deleteIfExists(staged.resolve(plugin + ".json"));
        return jar || json;
    }

    /** Backups of a plugin, newest first. */
    List<Path> backups(String plugin) {
        List<Path> out = new ArrayList<>();
        Path dir = backups.resolve(plugin);
        if (!safeName(plugin) || !Files.isDirectory(dir)) {
            return out;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "*.jar")) {
            files.forEach(out::add);
        } catch (IOException e) {
            return out;
        }
        out.sort(Comparator.comparing(StagingArea::modified).reversed());
        return out;
    }

    /** A backup's original file name, without the timestamp added when names collide. */
    static String originalName(Path backup) {
        return BACKUP_STAMP.matcher(backup.getFileName().toString()).replaceFirst("");
    }

    private static FileTime modified(Path p) {
        try {
            return Files.getLastModifiedTime(p);
        } catch (IOException e) {
            return FileTime.fromMillis(0);
        }
    }

    /**
     * Applies every staged update. Runs while the server stops, after the other plugins are
     * disabled; BGSCore's own jar goes last.
     *
     * <p>The old jars are found by reading {@code plugin.yml} of every jar directly in
     * {@code pluginsDir}, not from where the server loaded the plugin: Paper runs plugins from
     * remapped copies in {@code plugins/.paper-remapped/}, and a renamed or duplicate jar must go
     * too. For each plugin: copy its old jar(s) to backups, delete them, move the staged jar into
     * {@code pluginsDir} under its release file name. If an old jar can't be deleted (Windows keeps
     * loaded jars locked), the new jar goes to the server's update folder under the old jar's name
     * instead, which Paper swaps in at the next start.
     *
     * @return one line per plugin for the log
     */
    List<String> apply(Path pluginsDir, Path updateFolder, int keep) {
        List<String> log = new ArrayList<>();
        List<Staged> all = list();
        if (all.isEmpty()) {
            return log;
        }
        Map<String, List<Path>> installed = jarsByPluginName(pluginsDir);
        all.sort(Comparator.comparing((Staged s) -> s.plugin().equalsIgnoreCase(CORE)));
        for (Staged s : all) {
            List<Path> old = installed.getOrDefault(s.plugin().toLowerCase(Locale.ROOT), List.of());
            log.add(applyOne(s, old, pluginsDir, updateFolder, keep));
        }
        return log;
    }

    /** Plugin name (lower case) to the jars directly in {@code pluginsDir} that declare it. */
    static Map<String, List<Path>> jarsByPluginName(Path pluginsDir) {
        Map<String, List<Path>> out = new HashMap<>();
        try (DirectoryStream<Path> jars = Files.newDirectoryStream(pluginsDir, "*.jar")) {
            for (Path jar : jars) {
                if (!Files.isRegularFile(jar)) {
                    continue;
                }
                try {
                    String name = JarInfo.read(jar).name().toLowerCase(Locale.ROOT);
                    out.computeIfAbsent(name, k -> new ArrayList<>()).add(jar);
                } catch (IOException notAPlugin) {
                    // not ours to touch
                }
            }
        } catch (IOException e) {
            return out;
        }
        return out;
    }

    private String applyOne(Staged s, List<Path> oldJars, Path pluginsDir, Path updateFolder, int keep) {
        Path jar = staged.resolve(s.plugin() + ".jar");
        Path target = pluginsDir.resolve(s.fileName());
        String what = s.plugin() + " " + (s.from() == null ? "" : s.from() + " -> ") + s.to();
        try {
            for (Path current : oldJars) {
                backup(s.plugin(), current, keep);
            }
            for (Path current : oldJars) {
                try {
                    Files.delete(current);
                } catch (IOException locked) {
                    if (updateFolder == null) {
                        throw locked;
                    }
                    Files.createDirectories(updateFolder);
                    Files.copy(jar, updateFolder.resolve(current.getFileName()), StandardCopyOption.REPLACE_EXISTING);
                    cancel(s.plugin());
                    return "Staged " + what + " in the server's update folder (old jar is locked); applies at next start";
                }
            }
            Files.move(jar, target, StandardCopyOption.REPLACE_EXISTING);
            cancel(s.plugin());
            return (s.kind().equals("install") ? "Installed " : s.kind().equals("rollback") ? "Rolled back " : "Updated ")
                    + what + " (" + target.getFileName() + ")";
        } catch (IOException e) {
            return "Couldn't apply " + what + ": " + e.getMessage() + ". It stays staged for the next stop.";
        }
    }

    private void backup(String plugin, Path current, int keep) throws IOException {
        Path dir = backups.resolve(plugin);
        Files.createDirectories(dir);
        Path dest = dir.resolve(current.getFileName());
        if (Files.exists(dest)) {
            dest = dir.resolve(LocalDateTime.now().format(STAMP) + "-" + current.getFileName());
        }
        Files.copy(current, dest, StandardCopyOption.REPLACE_EXISTING);
        Files.setLastModifiedTime(dest, FileTime.fromMillis(System.currentTimeMillis()));
        List<Path> all = backups(plugin);
        for (int i = Math.max(1, keep); i < all.size(); i++) {
            Files.deleteIfExists(all.get(i));
        }
    }
}
