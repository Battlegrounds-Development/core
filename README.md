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
| `/bgs update` (or `/bgs status`) | Status of every installed BGS plugin against its GitHub releases |
| `/bgs update check` | Ask GitHub again now |
| `/bgs update <plugin\|all> [version\|latest\|rc]` | Link to the jar for that version (in-game installs come in the next update) |
| `/bgs versions <plugin> [page]` | Every release of a plugin, with the installed and pinned ones marked |

The update commands need `bgs.update` (default: op). Admins with it are told about updates when they join.

### Update checks

BGSCore checks GitHub for newer releases of the installed BGS plugins at startup and every 6 hours. It **only notifies**: nothing is downloaded or installed on its own, and a failed check never affects the server. GitHub is asked once per plugin per check; answers that haven't changed since the last check don't count against GitHub's hourly limit.

Settings are under `updater:` in `plugins/BGSCore/config.yml`:

- **`channels`**: set a plugin to `rc` to also be offered release candidates (`vX.Y.Z-rc.N`).
- **`pins`**: hold a plugin on an exact version, e.g. `bunker: 1.2.0`. A pinned plugin is never reported as outdated. This is the way to test an RC: install it, then pin it.
- **`enabled` and `check-interval-hours`**: turn the updater off, or change how often it re-checks (0 = startup only).

Only releases on BGSCore's major version are offered (see [versioning](https://github.com/Battlegrounds-Development/build-logic/blob/main/docs/versioning.md)).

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
