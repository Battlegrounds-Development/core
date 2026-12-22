# core architecture

## Modules
| Module | Artifact | Role |
|---|---|---|
| `core-api` | `me.remag501:core-api` (convention `me.remag501.bgs.java-library`) | Public API: service interfaces, enums, `BGSApi`. No implementation. |
| `core-plugin` | `BGSCore.jar` (convention `me.remag501.bgs.paper-plugin`) | The server plugin. `implementation project(":core-api")`; the jar task unpacks core-api into `BGSCore.jar` (core-plugin/build.gradle). `compileOnly` Oraxen. |

Packages: API in `me.remag501.core.api.*`, implementation in `me.remag501.core.internal.*`. Plugins must only import `me.remag501.core.api.*`.

## How plugins consume core-api
- `build.gradle`: `compileOnly "me.remag501:core-api:1.0.0"` (every plugin pins 1.0.0 today). The classes come at runtime from `BGSCore.jar`, so plugins must not shade core-api.
- `plugin.yml`: `depend: [BGSCore]`, so BGSCore enables first.
- Code: `BGSApi.tasks()`, `BGSApi.events()`, `BGSApi.commands()`, `BGSApi.ability()`, `BGSApi.combat()`, `BGSApi.attribute()`, `BGSApi.namespaces()`, `BGSApi.oraxen()`. Each looks up the Bukkit `ServicesManager` and throws `IllegalStateException` if BGSCore hasn't registered it (core-api/.../BGSApi.java:82-88).
- Plugins fetch services once in `onEnable` and pass them into their managers/listeners.

## Startup (CorePlugin.onEnable, core-plugin/.../CorePlugin.java:36-100)
1. Builds registries (`EventRegistry`, `TaskRegistry`) and managers (`AbilityManager`, `HeartbeatService`, `TaskManager`, `EventManager`, `CommandManager`, `NamespaceManager`, `AttributeManager`, `CombatManager`, `OraxenManager`, plus `WeaponManager`).
2. Starts `HeartbeatService` with `runTaskTimer(this, 0, 1)`: one main-thread tick drives every core task.
3. Registers the Oraxen mechanic factory `bgs` (`BgsMechanicFactory`), and again on `OraxenNativeMechanicsRegisteredEvent`, then reloads Oraxen items.
4. Registers every service with the `ServicesManager` at `ServicePriority.Normal`.
5. Sets `/bgs` executor and tab completer to `CommandManager`; registers `GlobalListener` and `CombatMathListener` (and `UpdateListener` once core#12 merges).

**Listeners inside Core:** every Bukkit listener is its own class (`*Listener`, implementing `Listener`) that only forwards events to a manager. `CorePlugin.onEnable` registers them all with `getServer().getPluginManager().registerEvents(...)`. Managers never implement `Listener` or register themselves. `EventService` (`BGSApi.events()`) is for plugins outside Core, not for Core's own code.

**Scheduling and server access inside Core:**
- `TaskManager` (the heartbeat) is Core's only scheduler. Nothing except `CorePlugin` starting the heartbeat (`heartbeat.runTaskTimer(this, 0, 1)`) touches the Bukkit scheduler.
- Managers get `TaskManager` passed into their constructor, as `WeaponManager` and `UpdateManager` do. Use `delay(ticks, …)` for one-off delays, `subscribe(owner, category, delay, interval, …)` with `stopTask(owner, category)` for repeats (`TaskManager.CORE_OWNER` for Core's own tasks), and `async(…)` with `runOnMain(…)` for slow I/O such as HTTP or file downloads (core#12). `async` runs on two `BGSCore-async` daemon threads; `runOnMain` is drained by a heartbeat task each tick; `CorePlugin.onDisable` calls `taskManager.shutdown()`.
- No static `Bukkit.*` calls in managers. Pass in what they need, built in `CorePlugin` from `getServer()`: a `PluginManager`, or a small record such as the updater's `ServerHooks` (plugin manager, `isStopping`, update folder). This keeps managers testable with MockBukkit.

`onDisable` only clears the task registry; Bukkit unregisters services, listeners and the heartbeat.

## Services
| API (`core-api`) | Implementation | What it does |
|---|---|---|
| `TaskService` | `TaskManager` → `HeartbeatService` + `TaskRegistry` | Keyed repeating tasks (`subscribe(owner, category, delay, interval, allowDuplicates, logic)`; the predicate returns `true` to stop), one-shot `delay(ticks, runnable)`, `stopTask(owner, category)`. Keys are `"<uuid>:<category>"`; duplicates get a random suffix. |
| `EventService` / `SubscriptionBuilder` | `EventManager` → `EventRegistry`, `GlobalListener` | Fluent subscriptions: `subscribe(Event.class).owner(uuid).namespace("x").filter(...).handler(...)`. With an owner, the handler runs only for events `GlobalListener` attributes to that player; without, it is global. `unregisterListener(owner, namespace)` removes owned ones. |
| `CommandService` | `CommandManager` | `registerSubcommand(label, executor)` adds `/bgs <label>`; the executor gets the args after the label. |
| `AbilityService` | `AbilityManager`, `AbilityState`, `AbilityMode` | Per-player ability state by string id: cooldowns (`startCooldown`, `start` active+cooldown), ultimates (`setupUltimate`, charges), stacks (`setupStocks`). `AbilityDisplay.XP_BAR` drives the player's level and XP bar each tick. |
| `CombatStatsService` | `CombatManager`, `CombatMathListener` | Damage multipliers per player and `source` string: weapon/target damage (attacker) and weapon/source defense (victim). `CombatMathListener` applies them to `EntityDamageByEntityEvent` at HIGH. `removeAllMods(player, source)` clears one source. |
| `AttributeService` | `AttributeManager` | Adds/removes `ADD_SCALAR` attribute modifiers keyed `bgs:<source>`. |
| `NamespaceService` | `NamespaceManager` | Shared PDC keys under namespace `bgs` (perk id, rarity, armor set, durability, map version, custom item id, ...) and `key(String)` for ad-hoc keys. |
| `OraxenService` | `OraxenManager` | Thin wrapper over `OraxenItems` (id lookup, item build, display name, PDC tag). |

### Events in detail
- `GlobalListener` (core-plugin/.../event/GlobalListener.java) has one Bukkit handler per supported event type and calls `EventRegistry.post(event, playerUuid)`. **Only event types listed there are delivered**; subscribing to any other class never fires.
- Ownership per event: damage-by-entity → attacker (or projectile shooter) and victim; entity damage → victim player; death → killer; player events → that player; world load/unload → globals only.

### Commands in detail
- `/bgs` (plugin.yml, no permission). Subcommands registered on main today: perk, reputation, item, armor, bunker, bunkeradmin, adventure.
- After #11: a bare `/bgs` shows the real version; tab completion filters; a disabling plugin's subcommands are removed; and `/bgs <sub>` enforces the permission of the owning plugin's own command (found by matching the executor object against the plugin's `PluginCommand`s, else by label).

## Threading
- Everything runs on the main thread: the heartbeat, event dispatch (except `AsyncPlayerChatEvent`, which Bukkit fires async and `GlobalListener` forwards as is), and command dispatch.
- Registries use `ConcurrentHashMap`, but global event lists are plain `ArrayList`s before #8.
- Ability and combat state is keyed by `UUID` and is never cleared on quit: cooldowns and mods survive relogs until their owner plugin removes them.

## Data files
None on main. BGSCore keeps all state in memory. (The updater in #12 adds `config.yml` with an `updater:` section.)

## Testing
- JUnit 5 + MockBukkit 4.83.0 in `core-plugin/src/test` (after #8–#11). `CorePlugin` itself can't be loaded in MockBukkit: it needs Oraxen (`MechanicsManager`, CorePlugin.java:62). Test managers directly, as `CommandManagerTest` and `GlobalListenerTest` do.

## Releases (core-api publishing)
- Versions come only from git tags. Pushing `vX.Y.Z` runs `.github/workflows/release.yml` (build-logic `release.yml@v2` with `publish: true`): it attaches `core-plugin/build/libs/BGSCore-*.jar` to a GitHub Release **and** publishes `me.remag501:core-api:X.Y.Z` to GitHub Packages.
- core and core-api always share one version: `BGSCore-1.4.0.jar` contains `core-api 1.4.0`.
- Plugins pin the **lowest** core-api they need. Adding an API method means: release core, then bump that plugin's pin, and its server needs BGSCore ≥ that version.
- Breaking core-api changes bump the fleet-wide major (all plugins move together); see build-logic `docs/versioning.md`. Prefer `default` methods when extending a service interface.
