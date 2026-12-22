# core gotchas

Line numbers are for `main` as of 2026-12-19. "Before #N" means the open PR fixes it.

## Events
- **Only events with a handler in `GlobalListener` are delivered.** `EventService.subscribe(SomeEvent.class)` for any other class registers fine and never fires. Add a handler in core-plugin/.../event/GlobalListener.java first.
- **Handlers run several times per event (before #8).** `EventRegistry.post` (EventRegistry.java:32-51) runs every *global* subscription on every call, and `GlobalListener.onDamage` posts up to 3 times (GlobalListener.java:32-47: no owner, attacker, victim). `EntityDamageByEntityEvent` reaches both `onDamage` and `onGeneralDamage` (GlobalListener.java:49-55), and `PlayerToggleFlightEvent` has two handlers (`onFlight` :77-80, `onGlide` :215-218). Seen in perks: a PvP death dropped two perks.
- One throwing handler stops the rest for that event, and global lists are `ArrayList`s, so subscribing from inside a handler can throw `ConcurrentModificationException` (EventRegistry.java:19, before #8).
- Owned subscriptions are keyed `owner → namespace`; registering the same owner+namespace for the same event **replaces** the previous handler (EventRegistry.java:24-26). Global ones (no owner) can't be unregistered at all.
- `EventManager.subscribe` logs at INFO on every call (EventManager.java:27); plugins subscribe per player, so this floods the log (FINE after #8).

## Tasks
- **Category prefix matching (before #9).** `hasTask`/`removeTask` use `startsWith` (TaskRegistry.java:58-69), so `stopTask(p, "iceman_ult")` also stops `"iceman_ult_dmg"`, and `"schematic-bunker_1"` matches `bunker_10`. Name categories so none is a prefix of another until #9 merges.
- **`delay(0, …)` can be lost (before #9).** `pollDelayedTasks` takes only the exact current tick (TaskRegistry.java:39-42), and the heartbeat runs early in the tick, so a delay scheduled for an already-polled tick never runs.
- Duplicate task suffixes are 4 hex chars (TaskManager.java:50), so two duplicates can collide (full UUID after #9).
- `unregisterAll(owner)` matches by UUID prefix only (TaskRegistry.java:27-30).
- **Existing code is not always the pattern to copy.** Some older classes take the plugin or call `Bukkit.*` directly. Check new code against "How Core code is wired" in architecture.md, not against the file next to it.
- **Work inside `TaskManager.async(…)` runs off the main thread.** Never call the Bukkit API there; hand results back with `runOnMain(…)`.
- A task's predicate returns **true to stop**. An exception also removes the task (HeartbeatService.java:38-45).
- Tasks outlive the plugin that created them across a plugin reload (before #9); `CorePlugin.onDisable` only clears the registry (CorePlugin.java:103-106).

## Combat
- **`ALL` modifiers never apply (before #10).** The fallback is `sourceMap.getOrDefault(null, 1.0f)` on an `EnumMap` (CombatManager.java:95).
- **Source defense uses the victim's category (before #10)** (CombatManager.java:79): a player victim is always `PLAYERS`, so defense against mobs never applies.
- `identifyCategory` (CombatMathListener.java:92-107) puts zombies/skeletons in `UNDEAD`, spiders in `ARTHROPOD`, aquatic mobs (guardians, squid, fish) in `WATER`, raiders in `ILLAGER`. `NON_PLAYER` only covers what's left (e.g. iron golems), so a `NON_PLAYER` mod does not cover most hostile mobs.
- Multipliers from different sources multiply together; there's no cap.

## Abilities
- `AbilityState.getBarProgress` can return NaN (ultimate with max 0, stacks with zero refill), and `Player#setExp(NaN)` throws inside `AbilityManager.onTick`, stopping the ability tick for all remaining players (AbilityState.java:85-105, AbilityManager.java:40-48; before #10).
- Only one ability owns a player's XP bar (`xpBarOwners`, AbilityManager.java:15, 51-60); timed abilities take it over from ultimates.
- Ability state is keyed by UUID and isn't cleared on quit (AbilityManager.java:14), by design: cooldowns survive relogs.

## Commands
- **`/bgs <sub>` skips the plugin command's permission (before #11).** `CommandManager.onCommand` calls the executor directly. Plugins that rely on plugin.yml `permission:` and have no check in their executor (reputation, items, armor, bunkeradmin) are open to every player through `/bgs`. core#11 enforces it; reputation#9 adds an executor check too.
- The executor receives `label` = the `/bgs` sub-label (e.g. `"perk"`), not the plugin command name; usage messages built from `label` look different under `/bgs`.
- On main, `/bgs` prints a hard-coded `Core v1.0` and points to a `/bgs help` that doesn't exist (fixed in #11).
- core#12 (updater) also adds an optional permission to `CommandService` as a default method; reconcile it with #11's plugin-command lookup when both are merged.

## Build and tests
- `CorePlugin` can't be loaded under MockBukkit: it calls Oraxen's `MechanicsManager` in `onEnable` (CorePlugin.java:62) and plugin.yml `depend: [Oraxen]`. Unit-test the managers directly.
- Tests that need a plugin with plugin.yml commands: `MockBukkit.loadWith(YourTestPlugin.class, new PluginDescriptionFile(reader))` (see `CommandManagerPermissionTest` after #11). The test plugin class must be public and not final.
- `BGSApi` lookups throw `IllegalStateException` when BGSCore isn't enabled (BGSApi.java:82-88). In other plugins' tests, mock the services or register fakes with the `ServicesManager`.
