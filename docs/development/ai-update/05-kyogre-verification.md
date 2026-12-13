# Stage 5 — Kyogre encounter verification

[AI update plan](README.md) · Previous [Fight or Flight compatibility](04-fight-or-flight.md)

**Goal.** Demonstrate a five-member fight that is already underway when players arrive. Prove that the same roles work on Fabric and NeoForge without disturbing existing encounters. This is a maintainer-run test plan. All results are pending.

## Run a test with one command

Use an operator account in a disposable world. Start in Spectator on Normal difficulty at a clear, loaded arena outside a dungeon zone. Most presets use **east (+X)** for the opposing side regardless of where you look. The water presets need water at their marked offsets at feet height or up to two blocks below. If a water position is missing, the command prints its coordinates before spawning anything.

```mcfunction
/eld test setup pokemon_pair
```

Each ordinary setup spawns its actors in one call, assigns encounter groups, and prints health and the same diagnostic information as `/eld combat inspect` in your chat. Use Tab to list the presets. These follow-up commands select your own nearby fixtures automatically.

```mcfunction
/eld test inspect
/eld test debug on
/eld test debug off
/eld test clear
```

Use `inspect` again after the fight begins. It prints the count and up to ten nearby fixtures. `clear` removes only your live, unowned fixtures within 64 blocks without awarding death loot. It does not remove ordinary mobs, caught Pokémon, or actors created by the legacy marker functions below. Clear between trials unless testing neighboring groups or separate dimensions.

### Combat, settings, and player relations

| Trial | Copy-ready setup | What to do after setup |
|---|---|---|
| Pokémon pair | `/eld test setup pokemon_pair` | Watch chase and repeated hits. Reuse with Fight or Flight absent, enabled, or with wild combat disabled. |
| Pillager pair | `/eld test setup pillager_pair` | Verify the Pillager has its crossbow and a shot lands. |
| Drowned pair | `/eld test setup drowned_pair` | Put water 11 blocks east and start at night. Repeat on dry ground with `/eld test setup drowned_land` to compare native restrictions. |
| Guardian pair | `/eld test setup guardian_pair` | Put water 11 blocks east. Break sight during a beam and check that a fresh beam can start. |
| Five-actor encounter | `/eld test setup kyogre` | Place water at `~11 ~ ~-1` and `~11 ~ ~3` or up to two blocks below, with a dry bank at the origin. Keep `~11 ~ ~-4` clear for Gastly. Check all five actors and actual hits. |
| Aggression settings | `/eld test setup pirate`, `/eld test setup defender`, or `/eld test setup neutral_defender` | Run each separately and switch to Survival. Toggle unprovoked aggression in Fight or Flight between runs. Verify the pirate initiates, the defender waits for damage, and the neutral defender ignores even a qualifying hit. |
| Move permissions | `/eld test setup pokemon_pair` and `/eld test setup no_moves` | Compare the default pirate role with an explicit move-disabled role. Optional Fight or Flight move execution and wind-up target swapping remain pending. These fixtures currently exercise native combat. |
| Ally and encounter isolation | `/eld test setup allies`, `/eld test setup adjacent_groups`, and `/eld test setup isolated` | Run each separately. Verify no unintended target for shared faction, distinct groups, or ungrouped spawns. |
| Cross-dimension isolation | `/eld test setup dimension_pirate` and `/eld test setup dimension_defender` | Run as the **same operator** in two dimensions at safe, loaded spots. Both enroll under the same named group. Inspect in each dimension. |
| Blocked path and sight | `/eld test setup blocked_path` | Put a removable wall between the spawn points before setup. Remove it after observing retry or backoff. The command leaves terrain alone. |

### Leash, damage, and lifecycle

The leash preset starts Gastly at the diagonal corner outside detection. Hold position or stay near the original arena while running the sequence. Wait for acquisition after `acquire` before moving the target past detection.

```mcfunction
/eld test setup leash
/eld test leash acquire
/eld test inspect
/eld test leash retain
/eld test inspect
/eld test leash break
/eld test leash return
/eld test inspect
```

The commands place the target at 11, 24, then 32 blocks east of Ariados's saved home. The return check places Ariados 18 blocks south with Gastly already beyond the leash. Look for no diagonal acquisition, retention inside the chase leash, disengagement beyond it, and a return inside the home radius.

| Trial | Copy-ready setup | What to do after setup |
|---|---|---|
| Retaliation and isolation | `/eld test setup retaliation` | Two defenders share the Drowned's group, and a third is in a neighboring group. Have only one Survival player deal damage. Repeat with a companion, absorption, expiry and refresh. |
| Arrow interception | `/eld test setup friendly_fire` or `/eld test setup cross_group_shot` | Run separately. Stay at the command position and switch to Survival. Inspect the stationary bystander's health and the shooter's debug result. Verify a clear shot lands in a control trial. |
| Capture and battle | `/eld test setup capture_allowed`, `/eld test setup capture_denied`, or `/eld test setup pokemon_pair` | Throw balls or initiate a normal battle. Use the pair to exercise suspension during combat. A guaranteed catch would bypass the behavior this test is meant to observe. |
| Peaceful and active instance | `/eld test setup pokemon_pair` or `/eld test setup instance_pair` | Change difficulty with `/difficulty peaceful` and `/difficulty normal`. For `instance_pair`, first stand inside a disposable active zone wide enough to include both spawn positions, then use the instance commands below. |
| Reload and restart | `/eld test setup persistence` | Inspect, run `/reload`, unload and reload the chunk, then save and reopen. Compare role, home, group, and equipment. Use the retaliation fixture separately for the timer restart check. |
| Profile loot and death effects | `/eld test setup loot_additional`, `/eld test setup loot_replace`, or `/eld test setup death_effect` | Run separately. The loot presets should each produce one paper probe drop, with the configured additional or replacement policy. In the effect preset, let Ceruledge engage before defeat so its configured death callback can arm. |

For a repeatable direct hit as the Survival test player, run this after setting up `retaliation`. The other player should remain in view without dealing damage.

```mcfunction
/damage @e[type=minecraft:drowned,tag=pp_eld_p5_case_retaliation,distance=..24,sort=nearest,limit=1] 4 minecraft:player_attack by @s
```

The next two commands update the **actual dungeon-rule state** of the instance holding your nearby `instance_pair` fixtures. Use them in a disposable test instance.

```mcfunction
/eld test instance complete
/eld test inspect
/eld test instance reactivate
```

### Actual structure markers and performance

For a marker-path check, use the functions below. Run `instance_markers` inside each of two neighboring active test zones, once per zone, with its eastward spawn positions still inside the intended zone. Use `legacy_markers` in a separate clean arena. Wait for the marker scan before inspecting. The legacy function includes the team/status Ceruledge, a custom sentry, a trader marker, and a legacy NBT Pillager. These actors are independent of the `/eld test` cleanup command.

```mcfunction
/function pp_legendarydungeons:test/phase5/instance_markers
/function pp_legendarydungeons:test/phase5/inspect_markers
```

```mcfunction
/function pp_legendarydungeons:test/phase5/legacy_markers
/function pp_legendarydungeons:test/phase5/inspect_markers
```

For a performance trial, use a clear arena roughly 26 blocks east and 15 blocks to either side of the origin. The idle and engaged grids use the same Ariados/Gastly mix. Idle puts each actor in a separate group. Engaged puts them in a shared fight. One engaged actor needs a Survival target to have anything to pursue. Clear between runs and repeat at 1, 10, 40, and 80 actors.

```mcfunction
/eld test stress idle 10
/eld test clear
/eld test stress engaged 10
```

Keep debug off for measurements. Loader switches, Fight or Flight config changes, a second player, capture and battle inputs, real structure protection checks, and process restarts still happen through their usual controls. Use the setup commands to repeat those trials with the same actors and layout.

## 1. Set up a repeatable encounter

1. Record build, loader, Minecraft, Cobblemon, Architectury, Fight or Flight version or absence, effective server settings and datapacks. Start on Normal difficulty in a disposable arena with clear ground, water, dry banks, lines of sight and a removable obstruction. Hold weather and time of day constant between runs.
2. Outside an active zone, use `/eld test setup kyogre`. Verify home, group and equipment from its chat output before interpreting a failure.
3. Begin with a spectator. Run each opposing pair alone in both directions with fresh actors. Observe selection, accepted target, approach or ranged stance, first health loss, a second attack and a clean reset. Then run all five together. A valid retained target can hide other eligible pairings.
4. Introduce two Survival players. Isolate each actor's player response by moving closer enemies out of range first. Repeat with a `neutral_defender` replacing Gastly. Use a second named group within detection range, then repeat with two neighboring rule-zone instances using role-tagged markers.
5. Run on both loaders in singleplayer and on a dedicated server. Use two connected players for attribution, overlap, reconnect and observer checks. Keep debug off during performance comparisons.

## 2. Verify the relationships

| Attacker | Innocent Survival player | Player who harmed a defender | Pirate members | Defender members |
|---|---|---|---|---|
| Pirate Pillager | Hostile | Hostile | Protected | Hostile |
| Pirate Ariados | Hostile | Hostile | Protected | Hostile |
| Defender Drowned | Native | Native | Hostile | Protected |
| Defender Guardian | Native | Native | Hostile | Protected |
| Defender Gastly | Neutral | Hostile during that player's window | Hostile | Protected |
| Alternate neutral Gastly | Neutral | Neutral | Hostile | Protected |

“Protected” includes intercepted damage. “Native” permits normal vanilla player targeting under the mob's own conditions. It does not authorize an ally hit. Verify the injured player's identity and the attacking entity before attributing a hit to Gastly.

## 3. Record the manual matrix

Use the [Stage 2 species selectors](02-native-combat.md#first-in-game-pass) and [Stage 3 encounter filters](03-retaliation-and-friendly-fire.md#first-manual-pass) for copy-ready inspection. Filter vanilla actors by exact entity type and group when running adjacent encounters.

Run each row independently, restoring the relevant baseline between trials. Repeat the core relationships with Fight or Flight absent and installed. For each pending cell, record pass, fail or blocked with the run ID, observed result and any trace. Treat missing evidence as pending.

| Scenario | Expected observation | Fabric | NeoForge |
|---|---|---|---|
| Add-on absent | Repeated native hits from both families. Equipped Pillager fires, Drowned acts under valid conditions and Guardian completes and resets a beam. | Pending | Pending |
| Reviewed 0.11.4 defaults | Same relationship matrix. No doubled attack or abandoned pursuit. | Pending | Pending |
| Unprovoked aggression off, then on | Pirates initiate either way. An innocent player remains safe from Gastly in bright and dark rooms. | Pending | Pending |
| Wild combat off | Native fallback still closes distance and lands valid hits. | Pending | Pending |
| Moves and ranged permissions toggled separately | Verified single-target moves respect both role and pack. Unsupported attacks fall back safely. | Pending | Pending |
| Diagonal, 21–24 blocks after acquisition, then beyond 28 from home | No corner acquisition. Pursuit continues inside the leash, breaks outside it and returns home. | Pending | Pending |
| Blocked path, lost sight or swapped target during wind-up | Bounded retries, clean reset, no redirected hit, stale shot or forbidden effect. | Pending | Pending |
| Two players, one provocateur | Only the responsible player and damaging companion become eligible. A refresh extends the 1,200-tick window. Zero loss does not. | Pending | Pending |
| Adjacent groups, adjacent instances, same group name in another dimension and ungrouped summons | No cross-target, cross-damage or shared provocation. | Pending | Pending |
| Successful, denied and failed captures, voluntary and automatic battles | Profile policy holds. No anger from failure or forced battle. Clean suspension and ownership transfer. | Pending | Pending |
| Peaceful, required instance completed, then reactivated | Encounter aggression pauses. No stale release. Surviving eligible actors recover. Record normal vanilla removals separately. | Pending | Pending |
| Datapack reload, chunk cycle and server restart | No double registration, changed home, rerolled gear or lost assignment. Session anger clears on restart. | Pending | Pending |

For a failure, isolate one pair and use [Stage 1 diagnostics](01-profiles-commands-and-diagnostics.md). Capture game tick, intended and accepted UUIDs, health delta, distances, activation state, Brain or goal state and backend reason. Route failures to [native targeting](02-native-combat.md), [damage attribution](03-retaliation-and-friendly-fire.md) or [optional hooks](04-fight-or-flight.md) using the first point of divergence.

## 4. Check existing features before sign-off

- **Old content.** Compare markers without `pp_behavior`, old `DungeonMob` summon NBT, `scs_dungeon_enemy` mobs and trader markers. Keep the existing `example/faction_test/defender_gastly` neutral. Check a wild and an owned Pokémon of the same species beside an enrolled actor.
- **Profiles and drops.** Use the [existing test matrix](../../testing/DUNGEON_POKEMON_TEST_MATRIX.md) for generation, cap flags, teams, spawn status, capture and additional or replacement loot. Compare direct defeat and a long battle. Check one configured delayed callback near `deathTime` 59, no extra drop and no death callback on capture. The [hotfix review](../../testing/HOTFIX_1.1.3_VALIDATION.md) distinguishes death time from elapsed ticks.
- **Dungeon rules.** Check zone tracking and protection, wind-charge triggers and [legendary completion](../../gameplay/LEGENDARY_SUMMONS_AND_DUNGEON_RULES.md). A Kyogre combatant's removal must never complete the separate tracked Rayquaza encounter. Check protected blocks while unsupported explosive moves stay disabled.

## 5. Compare load and runtime cost

Use the same hardware, JVM settings, world copy, actor mix, view distance and player count. Compare `a27d7cd` with the proposed build using equivalent legacy content, then compare legacy and enrolled actors on the proposed build. This separates the idle cost of installing the update from the cost of running an encounter.

| Trial | Evidence to record | Investigate before sign-off |
|---|---|---|
| Cold server start and repeated warm `/reload` with no enrolled actors | Time to ready, reload duration, profile counts, warnings and steady memory across repeated runs | Repeated file parsing, registrations, optional class loading when absent or a consistent slowdown outside baseline variation |
| 1, 10, 40 and 80 loaded actors, idle then simultaneously engaged, add-on absent and present | Typical and high-percentile milliseconds per tick, memory, client FPS and network behavior with two players | Repeated global scans, synchronized searches, path requests every tick or duplicated effects |
| Repeated obstruction, unload, capture, death and restart | Discovery and path attempts, loaded records, pending actions, debug entries and expiring provocation counts | Unbounded retry or log volume, forced chunks or retained state after its lifecycle ends |

**Completion decision.** Require observed loader parity, correct victim and lifecycle outcomes, unchanged unrelated content and explained performance differences. Record failures and deferred combinations separately. Do not treat an unsupported add-on build as certified. Production structures, raid routing, advanced movement and area effects remain separate work.
