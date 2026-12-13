# Dungeon Combat and Aggression Prototype

**Planning only · 12 December 2026 · Source baseline `a27d7cd` (1.1.3)**

This is the overarching AI update plan. The five stages below follow the milestones in section 5. Commands, behavior files and compatibility hooks are proposals. All gameplay and performance checks are pending maintainer verification.

| Stage | What must be demonstrated before moving on |
|---|---|
| [1. Profiles, commands and diagnostics](01-profiles-commands-and-diagnostics.md) | Commands and markers produce the same enrollment. Records survive reload and failures leave no stray actors. |
| [2. Native combat](02-native-combat.md) | Each pair can select, pursue, hit, disengage and reset with Fight or Flight absent. |
| [3. Retaliation and friendly fire](03-retaliation-and-friendly-fire.md) | A qualifying hit changes only the right player's relationship in one encounter. Allies remain protected. |
| [4. Fight or Flight compatibility](04-fight-or-flight.md) | Pack settings can change the permitted attack, while encounter roles remain authoritative. |
| [5. Kyogre verification](05-kyogre-verification.md) | The five actors pass the same manual matrix on both loaders, with regression and performance comparisons. |

The [earlier faction and raid roadmap](../DUNGEON_FACTION_AND_RAID_PLAN.md) describes the broader project. Its first two steps already supply faction data and both managers. This plan picks up the unfinished combat work, folds its proposed mob marker into Stage 1 and covers its friendly fire and encounter trials in Stages 3 and 5. Raid objectives stay deferred. The [1.1.3 compatibility baseline](../../COMPATIBILITY.md) stays unchanged.

## What the code review changes

The earlier Kyogre review found an empty-handed test Pillager. It did not establish why the Pokémon wandered or implicate Fight or Flight in the original failures. Record equipment, accepted targets, path progress and health change before changing AI. The later design decision gives the dungeon controller authority over explicitly enrolled Pokémon, including in packs that disable immediate wild aggression.

| Existing path | Reuse and risk |
|---|---|
| [Profile reload](../../../common/src/main/java/porker/pp_legendarydungeons/pokemon/spawn/PokemonProfileReloadListener.java) and [factions](../../../common/src/main/java/porker/pp_legendarydungeons/features/dungeon_factions/DungeonFactionService.java) | Add one behavior resource family. Compile IDs and selectors on reload, keep faction hostility directional and avoid another mob-specific copy of the rules. |
| [Feature discovery](../../../common/src/main/java/porker/pp_legendarydungeons/features/FeatureTicker.java) and [Pokémon spawning](../../../common/src/main/java/porker/pp_legendarydungeons/features/dungeon_pokemon/DungeonPokemonSpawner.java) | Route both marker types through the existing pass. A generation ID alone cannot recover a dungeon profile's capture, team, effects or loot. Preserve the source IDs separately. |
| [Pokémon manager](../../../common/src/main/java/porker/pp_legendarydungeons/features/dungeon_pokemon/DungeonPokemonManager.java) and [mob manager](../../../common/src/main/java/porker/pp_legendarydungeons/features/dungeon_mobs/DungeonMobManager.java) | Both already search, validate targets, check instances and return home. Consolidate shared decisions behind the existing service. Leave entity-specific lifecycle work in each manager. |
| [Instance lookup](../../../common/src/main/java/porker/pp_legendarydungeons/dungeon_rules/DungeonRuleManager.java) and [scheduler](../SERVER_TICK_SCHEDULER.md) | Bind at the spawn position. Never use the nearest unrelated dungeon, force chunks, add a second tick listener or re-scan the world for actors. |
| [Loot and death callbacks](../../../common/src/main/java/porker/pp_legendarydungeons/loot/pokemon/PokemonLootTableRegistrar.java) | End combat immediately on death. Retain the existing record long enough for loot and deferred effects. Keep battle credit separate from overworld retaliation. |

Only a valid explicit behavior assignment opts an actor into the new controller. Existing dungeon profiles without overrides, manual mob NBT, ordinary wild and owned Pokémon, unrelated mobs and legendary summons keep their existing paths.

**Proposed defaults to review before implementation.** A direct Pokémon summon uses the generation profile with normal capture and species loot. A structure marker with an explicit role waits for a resolved zone. An enrolled actor whose role disappears on reload keeps its identity and suspends combat until the role is restored. [Stage 1](01-profiles-commands-and-diagnostics.md) explains these choices and their regression checks.

## 1. Objective

Create a reusable, datapack-driven combat system for specialized Pokémon and vanilla mobs in Explore Legendary Dungeons.

The prototype will support Minecraft 1.21.1, Fabric and NeoForge through Architectury, with or without Fight or Flight Reborn installed.

**The dungeon's behavior profile will have final authority over aggression and target eligibility.** Fight or Flight can enhance how Pokémon attack, but its wild Pokémon aggression settings cannot prevent a dungeon Pokémon from fulfilling its assigned role.

The initial implementation will target the Kyogre encounter while remaining reusable for future structures.

## 2. Behavior profiles and summoning

### Reusable combat profiles

Load one server-data registry from the following datapack directory.

```text
data/<namespace>/dungeon_combat_profiles/
```

Combat profiles will be independent of Pokémon generation profiles, allowing the same Pokémon or mob to serve different roles in different encounters.

Ship four initial profiles.

| Behavior ID | Faction | Player behavior | Opposing faction |
|---|---|---|---|
| `pirate` | Pirate raiders | Immediately hostile | Attack defenders |
| `defender` | Kyogre defenders | Shared retaliation | Attack pirates |
| `neutral_defender` | Kyogre defenders | Always neutral | Attack pirates |
| `vanilla_defender` | Kyogre defenders | Native mob behavior | Attack pirates |

`vanilla_defender` will be restricted to vanilla mobs.

The proposed `pirate.json` uses the ranges from the faction test encounter.

```json
{
  "faction": "pp_legendarydungeons:pirate_raiders",
  "player_relation": "hostile",
  "aggression": {
    "enabled": true,
    "detection_range": 20.0,
    "chase_range": 28.0,
    "home_radius": 16.0,
    "return_speed": 1.0,
    "update_interval_ticks": 10,
    "exclude_creative": true,
    "exclude_spectators": true,
    "requires_active_dungeon_instance": false
  },
  "combat": {
    "allow_fight_or_flight_moves": true,
    "friendly_fire": false
  }
}
```

Player aggression is categorical. Detection range, pursuit distance, movement and retaliation duration provide further customization.

Reuse the existing directional `dungeon_factions` definitions and legacy target selectors. Reject malformed behavior IDs during loading and prevent invalid profiles from spawning unmanaged substitutes.

### Summoning commands

Register operator-level commands through Architectury's common command registration event.

```mcfunction
/eld summon pokemon <spawn_profile> <behavior> [group]
/eld summon mob <entity_type> <behavior> [group]
/eld combat inspect <entity>
/eld combat debug <entity> <on|off>
```

Provide autocomplete for registered profiles, behaviors and supported mob types. Omitted namespaces for mod-owned profile arguments resolve to `pp_legendarydungeons`.

These proposed commands assign all five actors to the same named test group. Use separate execution positions as described in Stage 5.

```mcfunction
/eld summon pokemon dungeon_enemy/common/ariados pirate kyogre_test
/eld summon pokemon dungeon_enemy/common/gastly defender kyogre_test
/eld summon mob minecraft:pillager pirate kyogre_test
/eld summon mob minecraft:drowned vanilla_defender kyogre_test
/eld summon mob minecraft:guardian vanilla_defender kyogre_test
```

These commands spawn at the command execution position, allowing positioning through `/execute positioned`.

The prototype will accept existing Pokémon spawn profiles and initially support Pillagers, Drowned and Guardians. Vanilla mobs receive normal spawn initialization exactly once, including appropriate native equipment.

For manual tests, provide copy-ready commands with a bounded nearest-entity selector whenever type, managed tag, species, or encounter data identifies the actor. Add a group filter or a temporary tag when multiple similar actors are nearby. Reserve UUID placeholders for cases that need the exact identity across moves or reloads. The [Stage 3 smoke test](03-retaliation-and-friendly-fire.md#first-manual-pass) shows both vanilla and Pokémon group filters.

### Structure integration

Extend the existing marker system with optional behavior selection. This example keeps the Ariados dungeon profile and assigns the pirate role.

```text
Tags:
  pp_feature
  pp_dungeon_pokemon
  pp_behavior=pp_legendarydungeons:pirate

CustomName:
  pp_legendarydungeons:example/common/ariados
```

Add equivalent `pp_dungeon_mob` markers using a supported vanilla entity ID as their custom name.

Existing Pokémon markers and profiles remain compatible. An explicit behavior ID overrides aggression, faction and target settings while preserving existing generation, capture, loot, status and combat-effect settings.

Persist the assigned behavior ID, home and encounter identity through the existing entity NBT systems. Command tags remain useful for identification and debugging. The persistent encounter record is authoritative.

## 3. Combat architecture

### Shared targeting service

Extend `DungeonFactionService` into the common decision point for both managers.

Every candidate must pass the same eligibility checks during acquisition, retention and attack execution.

- Correct faction relationship or explicit target rule.
- Valid player relationship and provocation state.
- Same dimension and encounter group for managed faction combat.
- Within detection range on acquisition and within pursuit bounds for the entire engagement.
- Alive, loaded and available for overworld combat.
- Outside incompatible battle, capture and recall transitions.
- Eligible under the current difficulty and dungeon state.

Exclude players from generic non-player target matching to close the existing targeting loophole.

Preserve valid current targets and select the nearest eligible replacement. Temporarily deprioritize enemies that cannot be reached. Continue using UUID-staggered searches and the existing shared scheduler.

No global entity scans will be introduced.

### Combat state machine

Each enrolled combatant will have one runtime combat state.

| State | Behavior |
|---|---|
| `IDLE` | Normal ambient behavior and bounded target discovery |
| `PURSUING` | Approach a validated target |
| `ATTACKING` | Execute an eligible attack and respect cooldowns |
| `RETURNING` | Disengage and navigate toward home |
| `SUSPENDED` | Yield to battle, capture, recall, a missing role, an inactive required instance or Peaceful difficulty |

Combat actors will respect three separate spatial limits.

- **Detection range** measures distance from attacker to candidate.
- **Chase range** bounds both combatants relative to the attacker's saved home.
- **Home radius** determines when an idle combatant should return.

An actor cannot continue pursuing an enemy outside its permitted area. Returning actors resume normal acquisition once back within their home radius.

Structure-spawned actors resolve their dungeon instance automatically. Manual summons outside a dungeon use their explicit group. Ungrouped manual summons receive isolated encounter identities to prevent accidental global faction aggression.

### Pokémon combat controller

Implement a dedicated server-side encounter combat controller for Pokémon explicitly enrolled through the new behavior system.

- Preserve Cobblemon's normal ambient Brain behavior while idle, including wandering, resting, swimming and flying.
- Prevent independent wild aggression, retaliation and panic transitions from selecting forbidden targets on enrolled Pokémon.
- During pursuit and attack, give the encounter controller exclusive responsibility for combat navigation and attack timing.
- Use Cobblemon's existing navigation and movement controls for terrain, swimming and flight.
- Suspend competing combat behaviors through narrowly scoped, per-Brain mixin guards. Keep memory expiry, sensing, battle transitions and entity lifecycle processing intact.
- Reassociate the controller whenever Cobblemon reconstructs the Brain.
- Avoid routine `ANGRY_AT` writes. Keep faction provocation in the encounter service.
- Use registered attack memory and inherited targets only where needed for the selected combat backend.

The native fallback will use Cobblemon's `doHurtTarget`, its normal melee hitbox convention, line-of-sight checks and a default 20-tick attack cooldown.

Recalculate navigation when the destination moves materially or the current path finishes. Detect stalled pursuit and back off temporarily instead of repeatedly requesting the same failed path.

### Vanilla mob combat

Retain native mob attack goals.

- Pillagers use their normal ranged behavior.
- Drowned preserve native melee, ranged and environmental restrictions.
- Guardians preserve normal stationary beam charging, interruption and reset.

Replace the current blanket target-retention mechanism for prototype actors with a managed target-only goal that consumes the scheduler's cached candidate.

Allow legitimate target clears, verify accepted target changes, and reject forbidden replacements. Remove generic combat navigation assistance for these actors so it cannot interfere with native attack goals.

Unregistered vanilla mobs remain unaffected.

## 4. Fight or Flight integration and faction protection

### Optional combat integration

Introduce a common `DungeonCombatBackend` interface with two implementations.

| Backend | Responsibility |
|---|---|
| `NativeDungeonCombat` | Basic Pokémon pursuit and melee combat |
| `FightOrFlightDungeonCombat` | Supported Fight or Flight attacks with native fallback |

Use Architectury to detect the installed mod and version. Initially target the reviewed Fight or Flight Reborn 0.11.4 release. Stage 4 distinguishes runtime detection from the earlier mixin selection step.

The optional adapter will be isolated from required classes and dependencies, with a separate conditional mixin configuration shared by both loaders.

For enrolled dungeon Pokémon, enforce the following behavior.

| Fight or Flight mechanic | Prototype behavior |
|---|---|
| Unprovoked aggression disabled | Hostile profiles still attack immediately |
| Wild combat disabled | Fall back to native dungeon attacks |
| Aggression coefficient and nature | Cannot override assigned hostility |
| Wild fleeing and panic | Cannot interrupt authorized pursuit |
| Wild move permissions | Respect the pack settings |
| Wild ranged attack permissions | Respect the pack settings |
| Hardcoded 20-block combat restriction | Use dungeon pursuit bounds and native fallback |
| Auto-targeting and self-defense | Subject to dungeon eligibility |
| Automatic forced battles | Suppressed for enrolled encounters |
| Aggressive Pokémon capture veto | Dungeon capture policy takes precedence |

Gate Fight or Flight's target claims and combat-start decisions for enrolled actors. Invoke its supported attack execution methods through the optional adapter, with one shared attack decision and cooldown per actor.

The initial move implementation will allow verified single-target melee and direct ranged moves. Unsupported moves, charges, explosions, area attacks, persistent hazards and forced movement fall back to native melee.

Revalidate the intended victim at attack release. Cancel stale attacks when the victim changes, becomes unavailable or leaves the encounter boundary.

Do not mutate Fight or Flight's global configuration or shared Pokémon species behavior.

An unsupported Fight or Flight version disables the optional move integration, logs a compatibility warning and uses the native backend. Full protection against that version's independent hooks remains unverified until reviewed.

### Shared faction retaliation

Store a timed record for each combination of the first four fields. Refresh the expiry value in place.

```text
Dimension
Dungeon instance or named encounter group
Victim faction
Responsible player UUID
Expiry game tick
```

Use a default retaliation duration of **1,200 game ticks (60 seconds at 20 ticks per second)**, refreshed by subsequent qualifying damage.

Only the following sources of actual health loss qualify.

- A player.
- A player-fired projectile.
- A player-owned Pokémon.
- A player-owned pet.

Canceled hits, fully blocked damage, fully absorbed damage and failed captures do not create shared anger.

Player-owned Pokémon and pets become eligible counterattack targets only after damaging the faction. Idle companions remain protected.

For the prototype, provocation expires with server shutdown. Faction identity and home positions persist.

### Friendly-fire protection

Use Architectury's common `EntityEvent.LIVING_HURT` event to block attributable allied damage.

Use thin loader-specific adapters to confirm actual health loss and lethal damage for provocation.

- **Fabric** — damage application health tracking with `AFTER_DAMAGE` and `AFTER_DEATH`.
- **NeoForge** — `LivingDamageEvent.Post` with deduplication of lethal outcomes.

Apply the same common policy to every actual victim. Protect unprovoked players from defender Pokémon and prevent duplicate provocation from a single damage event.

## 5. Implementation sequence and verification

### [Milestone 1 — Profiles, commands and diagnostics](01-profiles-commands-and-diagnostics.md)

- Add combat profile resources, validation and reload registration.
- Implement summon commands, marker integration and persistence.
- Add per-entity inspection and optional diagnostic logging.
- Confirm correct identity, home position, equipment and encounter membership.

### [Milestone 2 — Native combat prototype](02-native-combat.md)

- Implement shared eligibility and runtime combat states.
- Implement controlled Pokémon pursuit and basic attacks.
- Replace prototype vanilla target retention.
- Verify combat with Fight or Flight absent.

### [Milestone 3 — Retaliation and friendly fire](03-retaliation-and-friendly-fire.md)

- Implement damage attribution and per-player faction anger.
- Verify player-owned threats, allied protection and encounter isolation.
- Confirm cleanup on capture, death, unload and restart.

### [Milestone 4 — Fight or Flight compatibility](04-fight-or-flight.md)

- Implement the optional adapter and scoped compatibility hooks.
- Add supported single-target move execution and fallback.
- Verify capture, automatic battle suppression and attack revalidation.
- Confirm that ordinary wild and owned Pokémon retain normal modpack behavior.

### [Milestone 5 — Complete Kyogre prototype](05-kyogre-verification.md)

Use the five-member encounter to verify the intended relationship matrix. Test each pairing in isolation before combining them.

| Attacker | Survival player | Pirate members | Defender members |
|---|---|---|---|
| Pirate Pillager | Hostile | Protected | Hostile |
| Pirate Ariados | Hostile | Protected | Hostile |
| Defender Drowned | Vanilla | Hostile | Protected |
| Defender Guardian | Vanilla | Hostile | Protected |
| Defender Gastly | Retaliatory | Hostile | Protected |

Run the same manual verification matrix on Fabric and NeoForge.

| Scenario | Expected result |
|---|---|
| Fight or Flight absent | Complete native combat functionality |
| Fight or Flight installed with defaults | Identical faction relationships |
| Unprovoked aggression disabled | Pirates still initiate attacks |
| Unprovoked aggression enabled | Defenders remain neutral until provoked |
| Wild combat disabled | Native fallback maintains hostility |
| Supported moves enabled | Eligible Pokémon use supported moves |
| Target beyond 20 blocks but within chase bounds | Pursuit continues appropriately |
| Two players, one aggressor | Only the responsible player provokes defenders |
| Two adjacent encounters | No cross-instance targeting or shared anger |
| Capture or battle | Encounter combat suspends and cleans up appropriately |
| Peaceful difficulty | Dungeon aggression pauses |
| Chunk reload and server restart | Correct behavior ID, faction and home restored |

### Prototype completion criteria

The prototype is complete when the same behavior IDs produce reliable mixed Pokémon and vanilla combat on both loaders, independently of Fight or Flight's wild aggression settings, without changing unrelated Pokémon or mobs.

Production Kyogre structure population, raid objectives, advanced movement abilities and full area-effect compatibility remain subsequent development work.

Implementation will follow the project's existing testing preferences. Builds, automated tests and Minecraft launches remain maintainer-controlled unless explicitly requested.
