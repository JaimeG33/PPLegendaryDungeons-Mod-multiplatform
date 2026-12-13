# Stage 3 — Retaliation and friendly fire

[AI update plan](README.md) · Previous [Native combat](02-native-combat.md) · Next [Fight or Flight](04-fight-or-flight.md)

**Goal.** If Alice hurts a defender, a different defender in the same encounter may retaliate against Alice. Bob, his companions and defenders in the next room should see no change in their relationships. Verify with native combat first.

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

Keep a short-lived origin on an outstanding projectile when needed to recover shooter, faction, encounter and intended target after unload or capture. Retire it on impact, removal or bounded expiry. Invalidate a known stale encounter attack when the source can no longer act. Never keep a captured Pokémon enrolled to identify its last shot. Damage cancellation alone cannot undo a status effect or a forced battle. Stage 4 must guard those paths before execution.

## 2. Confirm loss once, then assign responsibility

Use a single common outcome carrying the affected encounter, victim faction, actual victim, responsible player, optional attacking companion, game tick and confirmed health loss. Capture identity while the victim's record is still available, including lethal hits. Resolve the direct entity and causing entity, then shooter or owner. Bound the ownership chain and reject ambiguous attribution. Never infer the responsible player from proximity, loot credit or the first battle participant.

| Boundary to verify | Evidence needed before updating anger |
|---|---|
| Common incoming event | Only veto forbidden hits here. A positive incoming amount can still be blocked or absorbed. |
| Fabric | Pair scoped before/after health tracking at damage application with [`AFTER_DAMAGE` and `AFTER_DEATH`](https://maven.fabricmc.net/docs/fabric-api-0.116.7%2B1.21.1/net/fabricmc/fabric/api/entity/event/v1/ServerLivingEntityEvents.html#AFTER_DAMAGE). Cover nonlethal, blocked and lethal paths separately. |
| NeoForge | Check [`LivingDamageEvent.Post.getNewDamage()`](https://lexxie.dev/neoforge/1.21.1/net/neoforged/neoforge/event/entity/living/LivingDamageEvent.Post.html#getNewDamage%28%29) against observed health loss. Correlate lethal outcomes without a second notification. |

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
