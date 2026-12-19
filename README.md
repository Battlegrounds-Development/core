# BGSCore

Shared services (events, tasks, commands, abilities, combat stats, namespaces, Oraxen) for the Battlegrounds plugins.

| Module | Output | Consumers |
|---|---|---|
| `core-api` | `me.remag501:core-api` on GitHub Packages | plugins: `compileOnly "me.remag501:core-api:<version>"` |
| `core-plugin` | `BGSCore-<version>.jar` on GitHub Releases | the server (`plugins/`), needs Oraxen |

Plugins only compile against `core-api`; `BGSCore.jar` bundles the API at runtime, so plugins must `depend: [BGSCore]`.

## Build

```bash
./gradlew build          # needs GitHub Packages access for the BGS convention plugin, see build-logic/docs/gradle-conventions.md
```

## Release

Tag `vX.Y.Z` (or `vX.Y.Z-rc.N`) on `main`. CI creates the GitHub Release with `BGSCore-X.Y.Z.jar` and publishes `core-api` X.Y.Z to GitHub Packages.
