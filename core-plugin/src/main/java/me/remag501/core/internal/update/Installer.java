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
    static final class InstallException extends Exception {
        InstallException(String message) {
            super(message);
        }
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
     * @param from the installed version text, or null for a plugin that isn't installed
     */
    Staged stage(String pluginName, String repo, String from, ReleaseInfo release, String by)
            throws InstallException {
        ReleaseInfo.Asset asset = release.jar()
                .orElseThrow(() -> new InstallException(release.tag() + " has no plugin jar attached"));
        if (!StagingArea.safeName(asset.name()) || !asset.name().endsWith(".jar")) {
            throw new InstallException("release file has an unexpected name: " + asset.name());
        }
        Path tmp = null;
        try {
            tmp = area.newTempFile();
            downloader.download(asset.downloadUrl(), asset.size(), asset.sha256(), tmp);
            checkJar(tmp, pluginName, release.version());
            Staged note = new Staged(pluginName, repo, from, release.version().toString(), asset.name(),
                    asset.sha256().toLowerCase(java.util.Locale.ROOT), from == null ? "install" : "update",
                    by, Instant.now().toString());
            area.stage(note, tmp);
            return note;
        } catch (IOException e) {
            throw new InstallException(e.getMessage());
        } finally {
            deleteQuietly(tmp);
        }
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

    private static void checkJar(Path jar, String pluginName, Version expected) throws IOException {
        JarInfo info = JarInfo.read(jar);
        if (!info.name().equalsIgnoreCase(pluginName)) {
            throw new IOException("the downloaded jar is " + info.name() + ", not " + pluginName);
        }
        if (Version.parse(info.version()).filter(expected::equals).isEmpty()) {
            throw new IOException("the downloaded jar says version " + info.version() + ", not " + expected);
        }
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
