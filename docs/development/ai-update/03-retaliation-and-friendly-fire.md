# Stage 3 — Retaliation and friendly fire

[AI update plan](README.md) · Previous [Native combat](02-native-combat.md) · Next [Fight or Flight](04-fight-or-flight.md)

**Goal.** If Alice hurts a defender, a different defender in the same encounter may retaliate against Alice. Bob, his companions and defenders in the next room should see no change in their relationships. Verify with native combat first.

## First manual pass

On Normal difficulty with Fight or Flight absent, create two neighboring groups outside a dungeon zone. Use two Survival players for the attribution trial.

```mcfunction
/execute positioned ~3 ~ ~ run eld summon mob minecraft:drowned vanilla_defender retaliation_a
/execute positioned ~7 ~ ~ run eld summon pokemon dungeon_enemy/common/gastly defender retaliation_a
/execute positioned ~ ~ ~7 run eld summon pokemon dungeon_enemy/common/gastly defender retaliation_b
```

Enable debug and inspect using the selectors below. Have one player hit the Drowned while the other stands nearby without attacking. Only the Gastly in `retaliation_a` should target the player who dealt damage. Look for `provokingPlayer` in the Drowned's trace and `provocationTargetTicks` on the retaliating Gastly. The Drowned's native player targeting runs independently.

```mcfunction
/eld combat debug @e[type=minecraft:drowned,tag=pp_dungeon_mob,distance=..24,sort=nearest,limit=1,nbt={"pp_legendarydungeons:DungeonMob":{Combat:{Group:"retaliation_a"}}}] on
/eld combat debug @e[type=cobblemon:pokemon,tag=pp_dungeon_pokemon,distance=..24,sort=nearest,limit=1,nbt={Pokemon:{Species:"cobblemon:gastly"},"pp_legendarydungeons:DungeonPokemon":{Combat:{Group:"retaliation_a"}}}] on
/eld combat debug @e[type=cobblemon:pokemon,tag=pp_dungeon_pokemon,distance=..24,sort=nearest,limit=1,nbt={Pokemon:{Species:"cobblemon:gastly"},"pp_legendarydungeons:DungeonPokemon":{Combat:{Group:"retaliation_b"}}}] on
/eld combat inspect @e[type=cobblemon:pokemon,tag=pp_dungeon_pokemon,distance=..24,sort=nearest,limit=1,nbt={Pokemon:{Species:"cobblemon:gastly"},"pp_legendarydungeons:DungeonPokemon":{Combat:{Group:"retaliation_a"}}}]
/eld combat inspect @e[type=cobblemon:pokemon,tag=pp_dungeon_pokemon,distance=..24,sort=nearest,limit=1,nbt={Pokemon:{Species:"cobblemon:gastly"},"pp_legendarydungeons:DungeonPokemon":{Combat:{Group:"retaliation_b"}}}]
```

In singleplayer, use these commands from Survival to apply or measure a hit. Use fresh actors for each trial.

```mcfunction
/damage @e[type=minecraft:drowned,tag=pp_dungeon_mob,distance=..24,sort=nearest,limit=1,nbt={"pp_legendarydungeons:DungeonMob":{Combat:{Group:"retaliation_a"}}}] 4 minecraft:player_attack by @s
/data get entity @e[type=minecraft:drowned,tag=pp_dungeon_mob,distance=..24,sort=nearest,limit=1,nbt={"pp_legendarydungeons:DungeonMob":{Combat:{Group:"retaliation_a"}}}] Health
```

For the absorption control, run this pair on a fresh Drowned.

```mcfunction
/effect give @e[type=minecraft:drowned,tag=pp_dungeon_mob,distance=..24,sort=nearest,limit=1,nbt={"pp_legendarydungeons:DungeonMob":{Combat:{Group:"retaliation_a"}}}] absorption 30 4 true
/damage @e[type=minecraft:drowned,tag=pp_dungeon_mob,distance=..24,sort=nearest,limit=1,nbt={"pp_legendarydungeons:DungeonMob":{Combat:{Group:"retaliation_a"}}}] 1 minecraft:player_attack by @s
```

Then complete the remaining trials.
1. Repeat with a player-fired arrow, a tamed pet and an owned Pokémon capable of dealing actual overworld damage. Use fresh actors for each trial. Only the damaging companion and its owner should become eligible. Try a fully absorbed hit and a lethal first hit in separate trials.
2. Intercept a pirate Pillager's shot with an allied combatant, then with an opposing actor from a different encounter. Inspect the actual victim's health and the Pillager's `lastDamage` debug entry. Verify a valid shot still lands in a control trial.
For a same-faction Pillager interception, stand on level ground and use these commands in a fresh arena. The shooter tag distinguishes the two otherwise identical actors. Stand still when you switch to Survival so the bystander stays in the line of fire.

```mcfunction
/gamemode spectator
/execute positioned ~12 ~ ~ run eld summon mob minecraft:pillager pirate friendly_fire_test
/tag @e[type=minecraft:pillager,tag=pp_dungeon_mob,distance=..24,sort=nearest,limit=1,nbt={"pp_legendarydungeons:DungeonMob":{Combat:{Group:"friendly_fire_test"}}}] add stage3_shooter
/execute positioned ~6 ~ ~ run eld summon mob minecraft:pillager pirate friendly_fire_test
/data merge entity @e[type=minecraft:pillager,tag=pp_dungeon_mob,tag=!stage3_shooter,distance=..8,sort=nearest,limit=1,nbt={"pp_legendarydungeons:DungeonMob":{Combat:{Group:"friendly_fire_test"}}}] {NoAI:1b}
/eld combat debug @e[type=minecraft:pillager,tag=stage3_shooter,distance=..24,sort=nearest,limit=1] on
/gamemode survival
```

After a shot intercepts the bystander, check its health and the shooter's recorded damage verdict.

```mcfunction
/data get entity @e[type=minecraft:pillager,tag=pp_dungeon_mob,tag=!stage3_shooter,distance=..8,sort=nearest,limit=1,nbt={"pp_legendarydungeons:DungeonMob":{Combat:{Group:"friendly_fire_test"}}}] Health
/eld combat inspect @e[type=minecraft:pillager,tag=stage3_shooter,distance=..24,sort=nearest,limit=1]
```

3. Refresh a visible retaliation timer with another hit, then let it expire. Confirm reconnect and chunk reload preserve the remaining player timer. Restart the server to check that actors retain enrollment and the timer is cleared. Repeat on the other loader.

## 1. Check the actual victim before damage

Register one server-side Architectury `EntityEvent.LIVING_HURT` listener through the existing common initialization path. Exit early for unrelated events. Reuse the Stage 2 relationship decision, including encounter identity, for **each actual victim**. A permitted target at launch gives no permission to hurt a bystander.

| Situation | Common decision |
|---|---|
| Attributable attack from an enrolled actor hits an ally with `friendly_fire=false` | Cancel the hit, including intercepted projectiles. Never select allies intentionally. |
| An attack from an enrolled actor crosses into a different managed encounter | Block faction damage, even if the factions are hostile. |
| A defender Pokémon hits an unprovoked player or an uninvolved companion | Cancel. Check personal eligibility again if a timer expired during flight. |
| Drowned or Guardian with `vanilla_defender` has a valid native player target | Preserve native player behavior. Faction anger must never become a prerequisite for this role. |
| A player or companion strikes an enrolled defender | Allow otherwise valid incoming damage. A neutral defender must still be able to take the initial hit. |
| Unrelated combat, terrain, falling or an unattributable environmental source | Leave normal handling intact. Never manufacture a player provocation. |

Keep the shooter, faction, encounter and intended target in a short-lived projectile record. A piercing projectile can check more than one victim during its 200-game-tick lifetime. Release the record on removal or expiry. The saved projectile tag makes a reloaded projectile without its runtime record harmless. An unavailable shooter or captured Pokémon cannot authorize a previous shot. Stage 4 will guard pre-damage move effects and forced battle paths.

## 2. Confirm loss once, then assign responsibility

Use a single common outcome carrying the affected encounter, victim faction, actual victim, responsible player, optional attacking companion, game tick and confirmed health loss. Capture identity while the victim's record is still available, including lethal hits. Resolve the direct entity and causing entity, then shooter or owner. Bound the ownership chain and reject ambiguous attribution. Never infer the responsible player from proximity, loot credit or the first battle participant.

| Boundary to verify | Evidence needed before updating anger |
|---|---|
| Common incoming event | Only veto forbidden hits here. A positive incoming amount can still be blocked or absorbed. |
| Fabric and NeoForge | Observe the exact before/after health value at the shared `LivingEntity.actuallyHurt` health write after armor and absorption. The same hook covers lethal and nonlethal hits. |

Both pinned loaders write health at the same method call. The shared hook measures clamped health loss once, including overkill, without correlating loader-specific damage and death events. An entirely blocked hit never produces a positive delta.

Keep adapters thin. Correlate by damage application, including nested calls. A victim UUID plus game tick can conflate two distinct hits. Drop incomplete observations after cancellation. A zero health delta, failed capture, battle request or battle faint never opens or extends a retaliation window.

## 3. Share a bounded timer through `DungeonFactionService`

- Key by dimension, typed encounter key, victim faction and responsible player UUID. Store an expiry game tick as the value. Qualifying loss at tick `T` opens the default window until `T + 1,200`, exclusive. A later qualifying hit refreshes the window from that hit. Use server game time, independent of staggered search intervals.
- A hit on **any** enrolled faction member, including a native defender, can provoke its `faction_retaliatory` allies. Keep `neutral` permanently neutral toward players and `hostile` independent of anger. Anger permits selection without forcing an immediate switch away from another valid target.
- Track only the actual damaging companion under that player's record. Check ownership again at use. A player's own hit never exposes their whole party. Drop a companion's eligibility on recall, transfer, death or expiry.
- Check expiry on access and prune stale entries in bounded batches through the existing scheduler. Actor unload or death drops local combat state while surviving allies retain the remaining window. Preserve expiry across chunk reload and reconnect within the same server session. Clear retired encounters and all transient maps on server stop. Do not serialize anger or broadcast it to every loaded actor.

## Manual verification and regression risks

Run with two Survival players, two defender Pokémon, a native defender and a second group within detection range. Observe `inspect` and health, with closer pirate distractions removed for retaliation trials.

| Trial | Pass condition |
|---|---|
| Alice damages the Drowned directly, then in fresh trials by projectile, owned Pokémon and pet. | The other retaliatory defender recognizes Alice. Only a companion that inflicted loss becomes eligible. Bob and the second group stay unaffected. |
| Repeat with cancelled, shield-blocked, fully absorbed and partially absorbed damage. Include a failed throw. | Only the portion that removes health qualifies. Zero-loss attempts cannot refresh a running timer. |
| Deliver a lethal first hit, then check surviving allies. Compare two distinct hits in one tick. | One update per accepted application, including lethal damage. No duplicate death credit or suppressed independent hit. |
| Hit at `T` and `T + 600`. Observe at `T + 1,200` and `T + 1,800`. | Still provoked at the first observation, expired at the second. Retained targets and delayed attacks respect expiry. |
| Intercept a shot with an ally, Bob or another group. Repeat during capture and unload. | Forbidden victims take no attributable damage. No anger is created by the veto. |
| Save, reload chunks, reconnect and restart. Repeat an overworld defeat and a battle defeat. | Only restart clears session anger by default. Existing loot, battle credit and delayed death callbacks run once where configured. |

**Exit when** both loaders agree on the responsible player, qualifying loss and expiry. Preserve [Pokémon loot and effect behavior](../../testing/DUNGEON_POKEMON_TEST_MATRIX.md) even when the final hit removes an actor from combat.
