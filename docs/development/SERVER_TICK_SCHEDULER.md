# Server Tick Scheduler

`ServerTickScheduler` is the mod's only Architectury server-tick event
registration.

It delegates to focused subsystems rather than placing gameplay logic in one
large class:

```text
EntityLegendarySummonTicker
FeatureTicker
DungeonPokemonManager
DungeonMobManager
CombatDiagnostics
CombatProvocation
ItemGimmickTicker
SecretTicker
ChartingQueue
PerformanceDiagnostics (opt-in)
```

Each subsystem owns its interval, indexes, state, and cleanup.

## Dungeon encounter scaling

`DungeonPokemonManager` tracks only Pokémon created or restored by the dungeon
Pokémon system. `DungeonMobManager` separately tracks only vanilla mobs that
carry managed dungeon-mob state.

It does not:

- Scan all entities in every dimension.
- Scan all Pokémon or vanilla mobs near every player.
- Force chunks to remain loaded.
- Reapply effects every game tick.
- Register one tick listener per Pokémon or vanilla mob.

Each managed Pokémon or vanilla-mob record is assigned a deterministic update
bucket from its UUID. This spreads encounter work across ticks while preserving
the configured update interval.

Target searches are:

- Bounded by `detection_range`.
- Performed only for loaded managed encounter entities.
- Reused while the current target remains valid.
- Split between the level player list and bounded living-entity queries only
  when a manager needs non-player faction or legacy targets.

Pokémon persistence is event-driven through Cobblemon save/load events. Vanilla
dungeon mobs persist their encounter state in the entity's normal NBT through a
shared `Mob` mixin, then re-register when that NBT is read. Neither manager
forces chunks to stay loaded.

## Performance measurements

See [Update 3](UPDATE_3.md) for dungeon registration skips, configuration changes, state timings and upgrade checks.

Add `-Dpp_legendarydungeons.performanceDiagnostics=true` to the game's JVM options for single-player, or the dedicated server's JVM options for multiplayer. Restart and look for `[ELD perf]` in `logs/latest.log`. Remove the option and restart to turn it off. Both loaders use the same common code.

The startup summary includes dungeon rule initialization. Subsequent summaries cover approximately 60 seconds of running server time each. Counters reset after each summary and on server stop. Timings are elapsed milliseconds summed over each interval. Compare equivalent routes with the same player count and distinguish first visits from revisits.

| Log fields | How to read them |
|---|---|
| `profiles`, `filterPasses`, `entries`, `tradeMs` | Wandering trader profile generations, filters evaluated, candidate entries examined and total generation time. A single six-roll slot in `random_cheap` or `random_nocheap` needs one filtering pass. Every roll still picks its own pool and entry. |
| `playerSearches`, `scanMs`, `anchors`, `secondarySearches`, `secondaryMs` | Player searches for feature markers, their elapsed time, distinct anchors processed per pass, then queries around those anchors and their elapsed time. Spawn logic is excluded from the two search timings. |
| `savedParents`, `savedZones`, `parentRegistrations`, `zoneRegistrations`, `registrationMs` | Current saved counts, registration calls during the interval and combined time in those calls. Compare the same tower revisit in a fresh and a mature save. |
| `zoneRefreshes`, `parentComparisons` | Zone rebuilds and records visited by nearest-parent searches, including records rejected by filters. Registration can cause many refreshes. These counters observe the existing linking rules. |

Trader and map data reloads, dungeon bootstrap and individual Dig operations log separately. Dig reports the positions scanned, matching targets, ownership comparisons at activation and completion, and successful transformations. Excavation timing includes the immediate neighbor updates and effects. Falling gravel can keep working on later ticks.

The separate option `-Dpp_legendarydungeons.traderSmokeTest=true` restores the older sample generator on data load and `/reload`. Leave it off for regular play. The sample generator handles item-based offers only and can warn about valid loot-table entries. JSON validation runs either way. With both options enabled the sample time is reported separately.

### Manual checks on Fabric and NeoForge

1. Start without either option and run `/reload`. Check the normal registry counts and absence of sample offers and performance summaries.
2. Enable diagnostics. Compare cheap and non-cheap profiles, enchanted loot and map-bearing offers. Confirm broad rolls still exclude villager-only pools and cartographers can still use them.
3. Visit Sky Pillar, leave and return. Compare the startup and interval summaries and verify spawning, protection and completion after a restart.
4. Try the [custom controller boxes](crystal_caves/D.md#two-independent-boxes) and the [original secret room](crystal_caves/DIG_SECRET_ROOM.md). Expect 100 and 2,080 scanned positions respectively. Target counts depend on matching stones.

## Adding another scheduled system

1. Keep the gameplay implementation in its own package.
2. Expose a method such as `tick(MinecraftServer, long)`.
3. Add one explicit call in `ServerTickScheduler`.
4. Keep expensive work behind an interval.
5. Prefer UUID/index lookups over repeated world scans.
6. Clear static runtime state during `SERVER_STOPPED`.
