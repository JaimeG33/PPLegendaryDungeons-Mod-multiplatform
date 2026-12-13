# Stage 1 — Profiles, commands and diagnostics

[AI update plan](README.md) · Next [Native combat](02-native-combat.md)

**Goal.** Give a maintainer a reliable way to create and inspect a specific combatant. Establish the current targeting and movement baseline before changing either. Run the initial observations without Fight or Flight.

## Stage 1 manual smoke check

In a disposable world outside a dungeon zone, run as an operator with Fight or Flight absent.

```mcfunction
/execute positioned ~3 ~ ~ run eld summon pokemon dungeon_enemy/common/ariados pirate kyogre_test
/execute positioned ~8 ~ ~ run eld summon mob minecraft:pillager pirate kyogre_test
/eld combat inspect @e[type=minecraft:pillager,tag=pp_dungeon_mob,distance=..24,sort=nearest,limit=1]
/eld combat debug @e[type=minecraft:pillager,tag=pp_dungeon_mob,distance=..24,sort=nearest,limit=1] on
```

```mcfunction
/eld combat inspect @e[type=cobblemon:pokemon,tag=pp_dungeon_pokemon,distance=..24,sort=nearest,limit=1,nbt={Pokemon:{Species:"cobblemon:ariados"}}]
```

Inspect both actors for the same named group, distinct homes, effective faction, and a crossbow on the Pillager. Check the server log, then turn debug off with the same selector. Try an unknown role and a Pokémon with `vanilla_defender`. Both commands should fail before insertion. Reload without a test role and restore it to check that enrollment survives and its effective faction updates. Save and restart to verify home, group and equipment persist.

This stage records explicit enrollment and resolves effective role data. The new role-driven target selection, movement and combat-effect refresh begin in Stage 2. Native mob goals and Cobblemon Brain behavior can still run. Use the legacy marker and summon-NBT examples for the pre-Stage 2 combat baseline. Debug reports incoming damage attempts and sampled health changes separately. An attempt or a health change alone cannot establish which attack caused accepted damage.

## 1. Keep three kinds of data separate

| Input | Responsibility | Proposed handling |
|---|---|---|
| `pokemon_spawn_profiles` | Species, generated properties, moves, spawn cap | Resolve once through `PokemonSpawnService.spawnProfile` and `PokemonGenerationResolver`. |
| `dungeon_pokemon_profiles` | References a spawn profile and supplies team, statuses, capture, effects, loot and legacy targeting | Keep the source dungeon profile ID. Apply `DungeonPokemonSpawnOptions` once during spawn. |
| `dungeon_combat_profiles` | New reusable role shared by both families | Override faction, player relation, aggression and selectors as one set. An omitted selector list means no extra selectors. Retain the other dungeon settings. |

Use the four roles and example JSON in the [master plan](README.md#2-behavior-profiles-and-summoning). Map `pirate` to `hostile`, `defender` to `faction_retaliatory`, `neutral_defender` to `neutral` and `vanilla_defender` to `vanilla`. Reject Pokémon assigned `vanilla`. Preserve existing player relations when no override was supplied. The [legacy Gastly faction example](../../../common/src/main/resources/data/pp_legendarydungeons/dungeon_pokemon_profiles/example/faction_test/defender_gastly.json) is already `neutral` even though it also contains a player selector.

Extend [PokemonProfileReloadListener](../../../common/src/main/java/porker/pp_legendarydungeons/pokemon/spawn/PokemonProfileReloadListener.java) and reuse its resource ID, JSON and replacement helpers. Keep spawn profiles available before dungeon validation. Coordinate validation with `DungeonFactionReloadListener` so role references see the same reload's factions. Do not rely on callback registration order alone. Read each folder once, pre-resolve faction IDs and selector keys, and publish valid roles together. Suggestions read the live registry.

Reject malformed IDs, unknown factions, invalid combinations, non-finite numbers and unsupported selectors with a file and field in the warning. Share the existing runtime bounds of 96 blocks for detection, 192 for chase and home, 0.1–3 for return speed and 5–100 ticks for updates. Validate the retaliation duration as a bounded positive tick count. Preserve existing packs' defaults.

## 2. Give commands and markers one enrollment path

Register the [four proposed commands](README.md#summoning-commands) once through Architectury in `LegendaryDungeons.init`. Require operator permission for all four. Resolve omitted mod namespaces to `pp_legendarydungeons`, suggest registered IDs and limit vanilla suggestions and execution to Pillager, Drowned and Guardian. Use the command source's level, position and rotation, including console and `/execute positioned`.

- **Pokémon command.** Accept a generation ID such as `dungeon_enemy/common/ariados`. Proposed default for a direct summon is normal capture and species loot with no extra team, forced status or dungeon effects. Store the generation ID separately with an optional dungeon profile reference. Never guess a dungeon profile by species or reverse lookup. Several profiles share that generation ID.
- **Pokémon marker.** Keep the dungeon ID in `CustomName`, such as `pp_legendarydungeons:example/common/ariados`. Pass the optional `pp_behavior=…` override into `DungeonPokemonSpawner`. Preserve `uncatchable=true` when capture is disallowed and the generation profile's spawn-cap flag.
- **Vanilla command or marker.** Use the supported entity ID as input and require one role. Initialize native spawning once at the final position, confirm insertion and call `DungeonMobManager.register` once. Never reroll equipment on load. Leave `scs_dungeon_enemy` and its command-based `CustomMobSpawner` alone.

Reuse `FeatureTicker` → `FeatureService` → the 80-block armor-stand query in `DungeonPokemonFeature` for both dungeon marker tags. Retain the 30-tick, 128-block outer pass and support separate or combined `pp_feature` anchors. Deduplicate inner marker UUIDs across overlapping anchors in the same pass. Reject conflicting tags and duplicate role values. Entity tags alone never enroll a living actor.

Validate before insertion. `PokemonSpawnService` already adds the entity to the level. If registration subsequently fails, undo partial registration and discard only the newly created entity. Consume a marker only after success. Leave failed markers retryable with bounded warnings.

## 3. Bind once and restore safely

Use `DungeonRuleManager.findInstanceAt` at the final home. It searches indexed active zones. Avoid `DungeonCompletionService.instanceAt` for membership because its 512-block fallback can select the next dungeon.

| Spawn context | Proposed identity within the dimension |
|---|---|
| Inside a resolved zone | Bind to its instance. Reject a conflicting manual group before spawning and explain which instance owns the position. |
| Manual summon outside zones | Use a named group, or a unique persistent identity per ungrouped summon. Never share a blank key. |
| Explicit role on a structure marker with no resolved zone | Keep the marker pending until a zone resolves. Existing markers without an override retain their old behavior. |

Keep group and instance keys distinct. A group cannot satisfy `requires_active_dungeon_instance`. Persist the assignment, home, source IDs and encounter key through `DungeonPokemonEventRegistrar` and `DungeonMobPersistentData`. Preserve the different `Home` formats, the mob's existing `Faction` snapshot and its first-tick resolution of missing homes in `DungeonMobPersistenceMixin`. Never overwrite an explicit saved zero.

For enrolled actors, resolve current role data by saved ID on reload. Update effective faction consistently for both families. Suspend unresolved assignments and retain their identity for recovery. Today `DungeonPokemonManager.tick` drops records with a missing dungeon profile. Handle direct summons and missing dependencies explicitly before that branch. Reload must never respawn, reroll or silently revert an actor to wild AI.

## 4. Observe without steering

`inspect` should show both Pokémon and entity UUIDs where applicable, source IDs, behavior, effective faction, player rule, group or instance, home, equipment, target and last rejection. Add state, cooldown, backend and provocation as later stages supply them. `debug` should be off by default, per entity, rate-limited and cleared on unload or stop. Trace decisions, actual target, Brain activity and memory, path progress, attack attempts and victim health changes. Read existing observations without invoking mutating AI methods.

## Manual verification and regression risks

| Trial on each loader | Pass condition |
|---|---|
| Use operator, non-operator, namespaced and short arguments. Summon away from origin. | Only authorized valid calls succeed. Suggestions refresh after reload. Home matches execution position. A fresh Pillager has its crossbow. |
| Compare direct Ariados, a role-tagged marker and the same marker without a role. Try `example/advanced/team_status_ceruledge`. | No guessed effects on direct summons. Marker options, sleep, team, capture, loot and spawn caps survive. Legacy targeting stays intact. |
| Place two players and overlapping anchors near one valid marker. Repeat with an invalid role and fix it. | One entity per successful marker. No orphan or warning flood. Nearby traders and old custom mob markers still work. |
| Remove and restore a role on reload. Unload, restart and inspect both families, including legacy manual NBT. | Stable identity, home and equipment. Missing roles stay diagnosable. No duplicate records or goals. |
| Toggle tracing during the same pair trial. | Record a baseline for selection, movement and actual hits. Diagnostics do not change combat decisions. |

**Exit when** both loaders reproduce the enrollment and recovery results and a trace can distinguish an unarmed actor, a rejected target and a stalled path. Combat success belongs to Stage 2.
