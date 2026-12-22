# core decisions

Settled by the owner (2026-12-19) or confirmed by PRs. Don't re-ask these.

## Commands
- `/bgs <sub>` admin subcommands are for **ops, the console and plugins only**; regular players never run them.
- `/bgs <sub>` must enforce **the same permission as the owning plugin's own command** (plugin.yml `commands.<name>.permission`). It used to skip it. Implemented in core#11, without a core-api change.
- A subcommand whose plugin command declares no permission (today `/bgs adventure`) stays open to everyone, like `/<command>`; core logs a warning when it is registered (after #11).
- Subcommand labels differ from plugin command names: perk→`/perks`, item→`/itemsbgs`, armor→`/customarmorsets`. Match by executor, not by name.
- Every security or permission fix comes with a test that fails before the fix (core#11 committed its failing test first).

## Combat
- **Golem Buster** (armor plugin): 0.75× damage taken normally and 0.25× during golem mode, against non-player mobs. That needs the core#10 fixes: `ALL` modifiers apply, and source defense is matched against the **attacker's** category.
- `CombatStatsService.calculateFinalDamage` keeps its public signature and old one-category semantics; the attacker/victim split is an internal overload (core#10).

## Events and tasks
- Each event subscription runs **exactly once** per event (core#8). Effects that were tuned around double firing get retuned, not preserved.
- Task keys match by **exact** category, not prefix (core#9). `delay(0, ...)` runs on the next tick.
- Subscriptions and tasks are dropped when the plugin that created them disables (core#8, core#9).
- Inside Core, listeners are separate `*Listener` classes registered in `CorePlugin.onEnable`, like `GlobalListener` and `CombatMathListener`. A manager never implements `Listener` or calls `registerEvents` on itself. `EventService` is for plugins outside Core (owner review on core#12).
- Inside Core, all scheduling goes through `TaskManager`: `delay`, `subscribe`/`stopTask`, and `async`/`runOnMain` for work that must leave the main thread. Only `CorePlugin` uses the Bukkit scheduler, to start the heartbeat. Managers never call `Bukkit.*` statically; `CorePlugin` passes in what they need (owner review on core#12).

## API and releases
- `core-api` changes are additive where possible (`default` methods), so plugins pinned to `core-api:1.0.0` keep compiling. Breaking changes mean a fleet-wide major bump.
- core and core-api share one version, from git tags only.

## Cross-plugin rules that touch core
- `/<plugin> reload` must never halt gameplay: running effects pick up new config without interruption, or keep running and use it from their next cycle.
- Remove config settings nothing reads instead of wiring them up.
- Vanilla `/team` isn't used on the server, so per-player scoreboards are fine.
