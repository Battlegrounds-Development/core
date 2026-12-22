# Battlegrounds-Development conventions (shared by every repo)

## Stack
- Paper **1.21.8**, **Java 21**, Gradle 9. The build applies the shared convention plugin `me.remag501.bgs.paper-plugin` from [build-logic](https://github.com/Battlegrounds-Development/build-logic).
- Plugins depend on `compileOnly "me.remag501:core-api:1.0.0"` (and `testImplementation` of the same artifact when tests need it). The `core` repo publishes core-api to GitHub Packages; the BGSCore server plugin provides events, tasks, commands (`/bgs <sub>`), combat and abilities at runtime.
- Tests: JUnit 5 + MockBukkit 4.83.0. A plugin main class must not be `final`, or MockBukkit can't load it.

## Building locally
```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
export GITHUB_ACTOR=<your-github-user> GITHUB_TOKEN=$(gh auth token)   # needed to read GitHub Packages
./gradlew build    # compile, tests, Checkstyle, plugin.yml validation, jar
```

## Versions and releases
- **The version comes from git tags only.** Never write a version in any file. Dev builds are `X.Y.Z-N-g<sha>-SNAPSHOT`.
- SemVer, with the **major shared fleet-wide** (currently 1). A PR titled `feat:` means the next release bumps the minor; `fix:` or `deps:` bumps the patch. A change made only of `ci:`, `docs:`, `build:` or `chore:` needs no release.
- To release, push a tag: `git tag -a vX.Y.Z -m "..." && git push origin vX.Y.Z`. CI builds the jar and publishes a GitHub Release with generated notes. CHANGELOG.md only points to GitHub Releases.
- Details: build-logic `docs/versioning.md`.

## CI
- Workflows are thin callers of build-logic's reusable workflows `@v2`; don't edit them per repo.
- The required check is `ci / Build & test`. SonarCloud, Snyk and dependency review report but never block.
- Every PR gets one updating CI comment (test jar link, checks, Sonar summary). Pushes to `main` upload a snapshot jar (kept 14 days).

## Pull requests
- Conventional titles (`feat:`, `fix:`, `perf:`, `refactor:`, `test:`, `docs:`, `chore:`). A title check labels the PR, and the labels sort the release notes.
- **Merges are rebase-only**, and history is kept: no squash merges. One logical step per commit.
- A PR that changes what players or admins see or do has a **Behaviour change** section.
- Don't change workflows, `gradle/`, `settings.gradle`, plugin versions or README badges in feature PRs.

## Code structure
- **Commands are top-level classes.** A class that implements `CommandExecutor` (and `TabCompleter`, if it completes) gets its own file in a `command/` package and ends in `Command` (`PerksCommand`, `UpdateCommand`). It takes what it needs through its constructor, usually the manager it calls. No inner or anonymous command classes. The command reads arguments and replies; the work stays in the manager.
- **Static methods are stateless.** No static mutable fields or singletons: state lives in an instance passed in through the constructor. `static final` constants are fine.
- **A class made only of static methods ends in `Util`** and has a private constructor. In a plugin it goes in a `util/` package (`ItemUtil`); in Core it stays in the feature package that uses it (`internal/update/UpdateMessageUtil`).
- Some existing code predates these rules (other package names, helpers without `Util`). Follow them for new or changed code; don't rename old code inside an unrelated change.

## Server rules for code
- No blocking I/O on the main thread (saves go to a background writer, and `onDisable` flushes synchronously). No Bukkit API calls from async threads.
- Key per-player state by `UUID`, never `Player`, and clean it up on quit.
- On disable, cancel tasks, unregister listeners, and restore world state (blocks, entities) the plugin changed.
- `/reload` and plugin reload commands must never halt gameplay. Running effects either pick up the new config without interruption or finish their current cycle.
- `/bgs <sub>` enforces the same permission as the plugin's own command. Admin subcommands are for ops and the console only.
