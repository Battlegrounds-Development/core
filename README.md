# BGSCore

[![CI](https://github.com/Battlegrounds-Development/core/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Battlegrounds-Development/core/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/Battlegrounds-Development/core?display_name=tag)](https://github.com/Battlegrounds-Development/core/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Battlegrounds-Development/core/total)](https://github.com/Battlegrounds-Development/core/releases)
![Paper](https://img.shields.io/badge/Paper-1.21.8-blue)
![Java](https://img.shields.io/badge/Java-21-orange)

Shared services (events, tasks, commands, abilities, combat stats, namespaces, Oraxen items) for every Battlegrounds plugin. Every BGS plugin requires it.

## Download

**[⬇ Download the latest release](https://github.com/Battlegrounds-Development/core/releases/latest)**: grab `BGSCore-<version>.jar` from the release's Assets.

- Release candidates (`-rc.N`) are pre-releases on the [Releases page](https://github.com/Battlegrounds-Development/core/releases).
- Every pull request's CI run attaches a test jar; the link is in the PR's "BGS CI" comment.
- Release jars carry build provenance. Verify with `gh attestation verify BGSCore-<version>.jar -R Battlegrounds-Development/core`.

## Requirements

| | Version |
|---|---|
| Server | Paper 1.21.8 |
| Java | 21 |
| [Oraxen](https://oraxen.com) | 1.205+ |

## Installation

1. Install Oraxen.
2. Drop `BGSCore-<version>.jar` into `plugins/` and restart. Install BGSCore before any other BGS plugin.

## Commands

| Command | Description |
|---|---|
| `/bgs <subcommand>` | Main command for the BGS suite; plugins register their own subcommands |
| `/bgs update` | Status of every installed BGS plugin against its GitHub releases |
| `/bgs update check` | Ask GitHub again now |
| `/bgs versions <plugin> [page]` | Every release of a plugin, with the installed, pinned and staged ones marked |
| `/bgs update <plugin\|all> [version\|latest]` | Download, verify and stage an update; it is applied when the server stops |
| `/bgs update cancel <plugin\|all>` | Un-stage before the restart |
| `/bgs pin <plugin> [version]` / `/bgs unpin <plugin>` | Hold a plugin on a version (default: the installed one) |
| `/bgs install [plugin] [version\|latest]` | Add a BGS plugin that isn't on the server yet (no plugin: list what can be installed) |

Viewing needs `bgs.update`; installing, cancelling and pinning need `bgs.update.install`. Both default to op. Admins with `bgs.update` are told about updates when they join.

### Updates

BGSCore checks GitHub for newer releases of the installed BGS plugins at startup and every 6 hours, and tells admins. **Nothing is installed on its own**: an admin runs `/bgs update <plugin>` or `/bgs update all`.

1. The release jar is downloaded off the main thread, only from `github.com/Battlegrounds-Development`, and its SHA-256 must match what GitHub published. The jar's `plugin.yml` must name the right plugin and version.
2. It is **staged** in `plugins/BGSCore/updates/staged/`. Nothing in `plugins/` changes yet, and `/bgs update cancel` undoes it.
3. When the server **stops** (not on `/reload`), BGSCore, which shuts down after the plugins that depend on it, backs up each old jar to `plugins/BGSCore/backups/<plugin>/` (newest 3 kept), removes it and moves the new jar in. If a jar is locked (Windows), the new one goes to the server's `plugins/update/` folder instead, and Paper swaps it in at the next start.

To go back after an update, the old jar is kept in `plugins/BGSCore/backups/<plugin>/`: stop the server, move the new jar out of `plugins/`, put the old one back, and start the server.

**Compatibility checks before anything is staged:**
- Only releases on BGSCore's major version are offered.
- A plugin built against a newer core-api than the BGSCore installed is refused, with a button to update BGSCore first. `/bgs update all` stages BGSCore first, so it handles this in one go. Plugins record this as `bgs-core-version` in `plugin.yml`, written by build-logic.
- Missing hard dependencies (`depend:`, e.g. PlaceholderAPI) are named after staging, so you can add them before restarting.

Testing a release candidate: `/bgs update adventure 1.4.0-rc.1`, then `/bgs pin adventure 1.4.0-rc.1` so you aren't told to move to the stable release, and restart. `/bgs unpin adventure` when done.

Settings are under `updater:` in `plugins/BGSCore/config.yml`:

- **`channels`**: set a plugin to `rc` to also be offered release candidates (`vX.Y.Z-rc.N`).
- **`pins`**: written by `/bgs pin`, or by hand, e.g. `bunker: 1.2.0`.
- **`keep-backups`**: how many replaced jars to keep per plugin (default 3).
- **`enabled` and `check-interval-hours`**: turn the updater off, or change how often it re-checks (0 = startup only).

See [versioning](https://github.com/Battlegrounds-Development/build-logic/blob/main/docs/versioning.md) for what major versions mean. GitHub is asked once per plugin per check; answers that haven't changed since the last check don't count against GitHub's 60-requests-per-hour limit for anonymous clients.

## For plugin developers

Compile against the API only. `BGSCore.jar` provides it at runtime.

```groovy
dependencies {
    compileOnly "me.remag501:core-api:1.0.0"
}
```

and in `plugin.yml`:

```yaml
depend: [BGSCore]
```

Entry point: `me.remag501.core.api.BGSApi` (`tasks()`, `events()`, `commands()`, `namespaces()`, `ability()`, ...). `core-api` is published to GitHub Packages with sources and javadoc jars.

## Project layout

| Module | Output |
|---|---|
| `core-api` | `me.remag501:core-api`, published to GitHub Packages |
| `core-plugin` | `BGSCore-<version>.jar`, attached to GitHub Releases; bundles `core-api` |

## Building from source

```bash
export GITHUB_TOKEN=$(gh auth token)   # GitHub Packages needs a token with read:packages, even for public packages
./gradlew build                        # core-plugin/build/libs/BGSCore-*.jar
```

Uses the shared [BGS Gradle conventions](https://github.com/Battlegrounds-Development/build-logic/blob/main/docs/gradle-conventions.md).

## Releasing

Versions come only from git tags (SemVer). Bump MAJOR only for breaking `core-api` changes.

```bash
git tag v1.1.0 && git push origin v1.1.0        # or v1.1.0-rc.1
```

CI attaches `BGSCore-1.1.0.jar` to a GitHub Release, publishes `me.remag501:core-api:1.1.0`, and attests provenance.

> Versions restarted at 1.0.0 with the move to Gradle. Older `v2.x` tags came from the previous Maven pipeline.
