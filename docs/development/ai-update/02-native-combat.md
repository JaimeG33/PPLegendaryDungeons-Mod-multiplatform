# Stage 2 — Native combat

[AI update plan](README.md) · Previous [Profiles and diagnostics](01-profiles-commands-and-diagnostics.md) · Next [Retaliation and friendly fire](03-retaliation-and-friendly-fire.md)

**Goal.** Demonstrate repeated, valid overworld hits without Fight or Flight on Fabric and NeoForge. Begin with Stage 1 traces of individual pairs. A target, combat effect or animation alone cannot establish that an attack landed.

## 1. Share the decision, keep the existing managers

`DungeonPokemonManager` and `DungeonMobManager` each implement `findTarget`, `isValidTarget`, player filtering, home and instance checks, interval bucketing and return logic. Move common calculations into the existing `DungeonFactionService` boundary, using one resolved view of the enrolled actor's record and role. Keep each manager responsible for its loaded records, lifecycle and entity-specific actions. Avoid a third entity index or parallel AI loop.

Use the same eligibility decision at acquisition, retention, native replacement, attack start and release. Return a reason for diagnostics. Recheck current facts without a fresh candidate search at every attack. Use the existing entity UUID lookups for these checks. Reserve `getRecordByPokemonUuid` for infrequent work such as loot resolution because it walks the loaded records.

1. Resolve the attacker and victim in the same server level. Reject self, removed, dead or unavailable entities. Check Peaceful, actor enablement, ownership changes, battle, capture and recall for both participants, including players. Respect `rulesAreActive()` for roles requiring an active instance.
2. For managed faction combat require matching dimension and encounter key. Never let an explicit selector bypass encounter isolation or ally protection. Prevent a legacy faction search from recruiting an enrolled actor across the boundary while preserving legacy-to-legacy behavior.
3. Route players through their own relation and game-mode checks first. Exclude them from `entity_tag`, `scoreboard_team` and `entity_type_tag` matches. `vanilla` accepts a valid native player selection without adding players to the proactive search. Treat `faction_retaliatory` as neutral until Stage 3. Protect idle companions.
4. Check directional `hostile_factions` or permitted explicit non-player selectors. Consult the effective behavior on both sides. Today's `factionOf` reads the Pokémon's dungeon profile and the mob's stored faction, which could otherwise disagree after an override.
5. Retain a valid target. Only when one is needed, choose the nearest valid replacement from a bounded query on the next due UUID bucket. Reuse compiled rules and squared distances. Skip repeated profile parsing, candidate list copying and per-candidate pathfinding.

| Spatial check | When it applies | Boundary trial with the proposed pirate profile |
|---|---|---|
| Detection, attacker to candidate | New acquisition only, including an exact distance check after the bounding box | 15 blocks east and 15 north is about 21.2 blocks away. Reject even if the query returns it. |
| Chase, attacker's saved home to **each** participant | Acquisition through release | After acquisition, separate the pair to 24 blocks while both remain within 28 of home. Keep pursuing. Moving either beyond 28 ends the engagement. |
| Home radius, actor to own home | Idle or disengaged | An idle actor 18 blocks out returns. Resume discovery inside 16. |

## 2. Give each actor one runtime state

Use the managers' existing `ServerTickScheduler` visits for cheap invalidation and cooldown timing. Keep expensive discovery staggered. A native goal or Brain guard must consult the same decision between visits. Never persist live targets, paths or pending attacks.

| State | Responsibility and transition |
|---|---|
| `IDLE` | Allow ambient behavior. Return if outside home radius. Acquire on the due bucket and enter pursuit or attack. |
| `PURSUING` | Track one validated target. Repath only after meaningful movement or completion. On stalled progress, back off that UUID temporarily and allow a reachable replacement. |
| `ATTACKING` | Check eligibility, sight, reach and cooldown at execution. Resume pursuit if range changes. Clear invalid intent and pending actions. |
| `RETURNING` | Only the home path owns movement. Bound retries for blocked homes. Reopen discovery once inside the radius. |
| `SUSPENDED` | Preempt combat and home navigation during incompatible transitions, disabled aggression, Peaceful, unresolved roles or a failed required-instance check. Re-evaluate from idle on resume. |

Distinguish an attack's own busy time from a battle or recall. Do not issue return paths during suspension. On capture or transfer to an owner, detach immediately. On death, stop attacking but preserve `DungeonPokemonDeathEffectBridge.observeDeathAndTick` and loot processing. Keep combat effects on their configured refresh schedule while a valid engagement continues.

## 3. Separate Pokémon combat from ambient Brain behavior

- Adapt [CobblemonAggressionBridge](../../../common/src/main/java/porker/pp_legendarydungeons/features/dungeon_pokemon/CobblemonAggressionBridge.java) for enrolled Pokémon. Stop routine `ANGRY_AT` writes. Synchronize registered `ATTACK_TARGET` or inherited targets only when needed. Confirm setter acceptance and clear only encounter-owned state. Check forbidden changes even when the inherited target is null.
- Attach the controller after registration and reassociate it when the Brain is rebuilt. Limit guards to that Brain's competing combat, panic and navigation tasks. Keep sensing, memory expiration, resting, ambient swimming, flight and battle transitions working. Avoid edits to species data or a global Brain cancellation.
- Use Cobblemon's navigation for pursuit and return. Let `NativeDungeonCombat` use normal melee reach, sight and `doHurtTarget` with a default 20-tick cooldown. One controller decides when an action may begin. Stage 4 can substitute a supported move at that decision.

## 4. Let vanilla attack goals run

For enrolled mobs, replace the `RETAINED_TARGETS` null-clear veto and `assistPursuit` in [VanillaMobAggressionBridge](../../../common/src/main/java/porker/pp_legendarydungeons/features/dungeon_mobs/VanillaMobAggressionBridge.java) with a target-only goal consuming the cached candidate. Install once per loaded mob. Leave the persistence mixin's NBT work intact. Allow native clears, invalidate stale cached targets and avoid restoring them in the same reset. Reject forbidden replacements and read back the accepted target, especially after NeoForge target events.

Keep attack navigation and timing with the native goals. Check for species-specific restrictions before changing them. A Guardian needs to stop, charge, interrupt and clear. A Drowned may legitimately decline a target under different light or water conditions.

## Manual verification and regression risks

| Trial without Fight or Flight | Pass condition |
|---|---|
| Use a spectator observer, clear ground and 10–12 blocks of separation. Try two grounded Pokémon, then pirate Ariados and defender Gastly. | No player strike needed. Trace target, path, first health loss, cooldown and second attack. Obstruct sight and confirm no melee through walls. |
| Pair one opposing Pokémon with each vanilla mob. Test equipped Pillager, Drowned in water and on land by day and night, and Guardian with interrupted sight. | Observe native attacks under valid conditions, including another Guardian beam after a reset. No competing chase path. |
| Try the three boundary trials, then put an unreachable enemy nearer than a reachable one. | No diagonal acquisition, endless path requests, target oscillation or pursuit outside the leash. |
| Give a neutral player's team or tag to an eligible non-player. Test Creative, Spectator, one-way hostility and adjacent groups. | Player rules hold, direction matters and no cross-group target is accepted. |
| Start a battle, recall, capture, change difficulty and complete a required instance. Restore conditions and rebuild the Brain. | No stale strike or forced walk home. Surviving actors resume cleanly. Captured Pokémon and unrelated wild mobs behave normally. |

**Exit when** each family can repeat an attack and disengage on both loaders. Record failed selection, navigation, goal execution and rejected damage separately. Stage 3 handles unintended victims and shared anger.
