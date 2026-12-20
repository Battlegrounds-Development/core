package me.remag501.core.internal.update;

import me.remag501.core.internal.update.StagingArea.Staged;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Downloads, verifies and stages releases, and stages rollbacks from backups. No Bukkit threads here. */
public final class Installer {

    /** A reason an install was refused, worded for the admin. */
    static class InstallException extends Exception {
        InstallException(String message) {
            super(message);
        }
    }

    /** The release needs a newer BGSCore than the one installed (or staged). */
    static final class NeedsNewerCore extends InstallException {
        private final String required;

        NeedsNewerCore(String plugin, String version, String required, String have) {
            super(plugin + " " + version + " needs BGSCore " + required + " or newer; this server has " + have);
            this.required = required;
        }

        String required() {
            return required;
        }
    }

    /** What was staged, plus anything the admin should know about it. */
    record Result(Staged staged, List<String> missingDependencies) {
    }

    private final Downloader downloader;
    private final StagingArea area;

    public Installer(Downloader downloader, StagingArea area) {
        this.downloader = downloader;
        this.area = area;
    }

    StagingArea area() {
        return area;
    }

    /**
     * Downloads {@code release} for {@code pluginName}, checks it, and stages it.
     *
     * @param from        the installed version text, or null for a plugin that isn't installed
     * @param installedCore the running BGSCore version; a staged BGSCore update counts instead
     * @param installedPlugins names of the plugins on the server, for the dependency warning
     */
    Result stage(String pluginName, String repo, String from, ReleaseInfo release, String by,
                 Version installedCore, java.util.Set<String> installedPlugins) throws InstallException {
        ReleaseInfo.Asset asset = release.jar()
                .orElseThrow(() -> new InstallException(release.tag() + " has no plugin jar attached"));
        if (!StagingArea.safeName(asset.name()) || !asset.name().endsWith(".jar")) {
            throw new InstallException("release file has an unexpected name: " + asset.name());
        }
        Path tmp = null;
        try {
            tmp = area.newTempFile();
            downloader.download(asset.downloadUrl(), asset.size(), asset.sha256(), tmp);
            JarInfo info = checkJar(tmp, pluginName, release.version());
            checkCore(info, installedCore);
            Staged note = new Staged(pluginName, repo, from, release.version().toString(), asset.name(),
                    asset.sha256().toLowerCase(java.util.Locale.ROOT), from == null ? "install" : "update",
                    by, Instant.now().toString());
            area.stage(note, tmp);
            return new Result(note, missingDependencies(info, installedPlugins));
        } catch (IOException e) {
            throw new InstallException(e.getMessage());
        } finally {
            deleteQuietly(tmp);
        }
    }

    /** BGSCore must be at least the version the plugin was built against (D4). */
    private void checkCore(JarInfo info, Version installedCore) throws InstallException {
        if (info.coreVersion() == null || info.name().equalsIgnoreCase(StagingArea.CORE)) {
            return; // built before the field existed, or BGSCore itself
        }
        Optional<Version> required = Version.parse(info.coreVersion());
        if (required.isEmpty()) {
            return;
        }
        Optional<Version> have = area.get(StagingArea.CORE).flatMap(s -> Version.parse(s.to()));
        if (have.isEmpty()) {
            have = Optional.ofNullable(installedCore);
        }
        // A dev build of 1.2.0 sorts after 1.2.0, so it satisfies "1.2.0 or newer" too.
        Version need = required.get();
        boolean ok = have.map(h -> !need.isNewerThan(h)).orElse(true);
        if (!ok) {
            throw new NeedsNewerCore(info.name(), info.version(), need.toString(), have.get().toString());
        }
    }

    /** Hard dependencies ({@code depend}) that aren't on the server and aren't being installed. */
    private List<String> missingDependencies(JarInfo info, java.util.Set<String> installedPlugins) {
        java.util.Set<String> have = new java.util.HashSet<>();
        installedPlugins.forEach(p -> have.add(p.toLowerCase(java.util.Locale.ROOT)));
        area.list().forEach(s -> have.add(s.plugin().toLowerCase(java.util.Locale.ROOT)));
        return info.depend().stream().filter(d -> !have.contains(d.toLowerCase(java.util.Locale.ROOT))).toList();
    }

    /** Stages the newest backup whose version differs from {@code installed}. */
    Staged stageRollback(String pluginName, String repo, String installed, String by) throws InstallException {
        List<Path> backups = area.backups(pluginName);
        Optional<Version> current = Version.parse(installed);
        for (Path backup : backups) {
            JarInfo info;
            try {
                info = JarInfo.read(backup);
            } catch (IOException e) {
                continue;
            }
            boolean same = info.version().equals(installed)
                    || current.isPresent() && Version.parse(info.version()).map(current.get()::equals).orElse(false);
            if (same || !info.name().equalsIgnoreCase(pluginName)) {
                continue;
            }
            Path tmp = null;
            try {
                tmp = area.newTempFile();
                Files.copy(backup, tmp, StandardCopyOption.REPLACE_EXISTING);
                Staged note = new Staged(pluginName, repo, installed, info.version(),
                        StagingArea.originalName(backup), "", "rollback", by, Instant.now().toString());
                area.stage(note, tmp);
                return note;
            } catch (IOException e) {
                throw new InstallException(e.getMessage());
            } finally {
                deleteQuietly(tmp);
            }
        }
        throw new InstallException(backups.isEmpty()
                ? "there are no backups of " + pluginName + " yet (one is kept each time an update is applied)"
                : "every backup of " + pluginName + " is the version already installed");
    }

    private static JarInfo checkJar(Path jar, String pluginName, Version expected) throws IOException {
        JarInfo info = JarInfo.read(jar);
        if (!info.name().equalsIgnoreCase(pluginName)) {
            throw new IOException("the downloaded jar is " + info.name() + ", not " + pluginName);
        }
        if (Version.parse(info.version()).filter(expected::equals).isEmpty()) {
            throw new IOException("the downloaded jar says version " + info.version() + ", not " + expected);
        }
        return info;
    }

    private static void deleteQuietly(Path p) {
        if (p == null) {
            return;
        }
        try {
            Files.deleteIfExists(p);
        } catch (IOException ignored) {
            // a leftover .part in updates/tmp is harmless; it is never read
        }
    }
}
