# Stage 5 — Kyogre encounter verification

[AI update plan](README.md) · Previous [Fight or Flight compatibility](04-fight-or-flight.md)

**Goal.** Demonstrate a five-member fight that is already underway when players arrive. Prove that the same roles work on Fabric and NeoForge without disturbing existing encounters. This is a maintainer-run test plan. All results are pending.

## 1. Set up a repeatable encounter

1. Record build, loader, Minecraft, Cobblemon, Architectury, Fight or Flight version or absence, effective server settings and datapacks. Start on Normal difficulty in a disposable arena with clear ground, water, dry banks, lines of sight and a removable obstruction. Hold weather and time of day constant between runs.
2. Outside an active zone, use the five [proposed summon commands](README.md#summoning-commands) with `kyogre_test`. Set distinct execution positions via `/execute positioned`. Place pirates on the dry bank, Gastly opposite, Guardian in water and Drowned beside it. Start opponents 10–12 blocks apart. Verify home, group and equipment before interpreting a failure.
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
