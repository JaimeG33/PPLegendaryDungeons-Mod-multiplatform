# ELD Pillager Pirate 1.1 — changes since the original AI handoff

**Source snapshot:** `9adcbf6` (Pillager Pirate 1.1), Minecraft Java 1.21.1, Architectury, Fabric and NeoForge. This addendum compares the first combat handoff with the current code. The older Git commit `5635909` only contains the inert preview, so a diff between those commits also includes the original AI.

**Entity:** `pp_legendarydungeons:pillager_pirate`. The ship event's named vanilla Pillager and the decorative SAS stand remain separate. See the [full implementation handoff](pillager-pirate-implementation.md) for the baseline and the [playtest guide](pillager-pirate.md) for manual trials.

The Pirate now remembers how each player fights, spends offensive spell opportunities on permanent equipment upgrades, and switches weapons for short attack sequences. The most important distinction for further development is that **a tactic can request an upgrade, but only a legal spell cast can pay for it**.

## 1. Balance changes

| Stat | First combat handoff | Current |
| --- | ---: | ---: |
| Maximum health | 30 | 40 |
| Armor | 10 | 12 |
| Armor toughness | 0 | 4 |
| Knockback resistance | 0.10 | 0.15 |
| Once-per-life healing trigger | Fixed at 6 HP | At or below 20% of current maximum, normally 8 HP |

Instant Health II still restores 8 HP. A fresh Pirate at exactly 8 HP can reach 16 HP. The original 15 raw iron axe damage, +2 crossbow impact bonus, difficulty-scaled spread, shield-based Speed II unlock and 0.40 movement speed remain in place.

## 2. Reading the new code

Start in [PillagerPirate.customServerAiStep][entity]. It still owns the server decision order. The new behavior uses four helpers in the [entities package][entities].

| Class | Responsibility |
| --- | --- |
| `PirateTactics` | Per-player evidence, distance windows, side preference, Fortify and splash opportunities |
| `PirateUpgrades` | Spell replacement, upgrade odds, weapon identity, enchantments and special ammunition |
| `PiratePlan` | Weapon storage, hand transitions, attack sequences, safety checks, throw recovery and deadlines |
| `PirateTrident` | Registered `pp_legendarydungeons:pirate_storm_trident` projectile, controlled impact and return |

`PirateMemory` still selects targets and counts shield blocks. `PirateSpells.available` identifies a legal spell without spending it. `PirateWeapons` tracks the real bow through swaps and executes both hands. `PirateTuning` contains shared balancing constants. The existing [registration class][registration] and [renderer][renderer] now also register the storm projectile and its vanilla `ThrownTridentRenderer`.

**Tick order.** Update targets, plans, observations, summons, gear and timers. Finish any active exclusive action first. Then consider healing, fire resistance, water breathing, target loss, first Speed II, Fortify, magic, tactical attacks and repeat Speed II in that order. Timers continue during exclusive actions. `Action.IDLE` can coexist with an active weapon plan.

## 3. How the Pirate reads a player

Two independent histories drive the encounter. Incoming player attacks teach the Pirate about that player. The Pirate's own attacks blocked by opponents still feed its lifetime Speed II counter.

- Track up to 32 player UUIDs per Pirate. Accepted `AbstractArrow` hits, including thrown tridents, and direct `PLAYER_ATTACK` hits use separate timestamp queues. Three hits of one kind within 300 ticks establish recent pressure of that kind.
- Sample every 10 ticks. Seven qualifying samples in a ten-sample window establish close (≤5 blocks), far (≥12) or very far (≥18). Sight or a recent shot supplies evidence. Very far also counts as far. An unsuccessful window breaks the corresponding streak.
- Switching opponents clears unfinished sampling and target-bound plans. Completed histories remain separate and expire after 600 disengaged ticks, death or leaving the level.
- Smooth side alignment over eight ticks relative to body yaw and handedness. Retreat favors a shot. An elevated opponent with no usable path favors a throw. Side scores influence counter selection and Assault timing. Real reach, line of sight and weapon availability still gate attacks.

| Response | Trigger |
| --- | --- |
| Melee upgrade or chain | Close window plus three recent melee hits. A chain also needs a landed axe opener. |
| Ranged counter | Three recent ranged hits, visible opponent beyond 5 and within 24 blocks, available storm trident and bow. Shared cooldown is 500 ticks. |
| Fortify | Three consecutive far windows plus ranged pressure and no active Resistance. Resets after 600 consecutive ticks without a valid target. |
| Ranged Assault | Five consecutive very-far windows or ten total far windows, plus current ranged pressure and an available storm trident. |

**Example.** A player maintaining 19 blocks and repeatedly hitting the Pirate can qualify for Fortify after about 15 seconds and Assault after about 25 seconds. A visible bystander at the same distance supplies no hits. These times are eligibility thresholds. Casting, equipment availability and other actions can delay execution.

## 4. Magic and equipment progression

`FORTIFY` uses the existing 32-tick drink sequence with Strong Turtle Master. Resistance IV and Slowness VI last 20 seconds. Completion records the drink and requests a ranged upgrade if the original opponent is still selected.

At each legal magic opportunity, prefer a Fortify request, then an eligible melee stage, then continued ranged pressure after Fortify or a completed counter. Continued pressure requires two fresh ranged hits since the last successful upgrade and three recent ranged hits overall.

| Source spell | Earliest engagement time | Start range | Cooldown spent | Occupied time |
| --- | ---: | ---: | ---: | ---: |
| Vexes, first priority if below cap | 160 ticks | 24 blocks | 600 ticks | 100 ticks |
| Fangs | 60 ticks | 20 blocks | 240 ticks | 40 ticks |

An eligible upgrade initially has a **50%** chance. After success the next opportunity has **0%**, the following one **25%**, then **50%** thereafter. Ordinary casts advance the progression even when no upgrade is useful.

`UPGRADE` spends only the selected spell's cooldown. At +20 ticks, recheck the same target, eligibility, sight, 24-block release range, equipment identity and stage. Failure keeps the spent cooldown and action duration. Success changes the equipment once and resets the odds. Neither outcome also creates fangs or Vex reservations.

| Outcome | Result |
| --- | --- |
| Crossbow | Multishot I, Quick Charge III and Piercing IV together. A fresh load normally takes 10 ticks. Ordinary aim stays at 20 ticks. |
| Axe, first and second stages | Add Sharpness +2 then +3 and Knockback +1 each time, capped at V and II. Nominal raw hits progress from 15 to 16.5 to 18. |
| First tipped discharge | Uniformly select one level-I effect from the table below. |
| Second tipped discharge | Put all five effects on every arrow in one discharge after the first special volley leaves the bow. No automatic refill. |

`EnchantmentHelper.updateEnchantments` edits the actual stack. Exceptional combinations are local to that equipment. Existing charged ammunition stays intact. A preloaded single arrow remains a single arrow even after Multishot is added.

| Tipped effect | Custom duration on hit |
| --- | ---: |
| Instant Damage I | Instant |
| Levitation I | 8 seconds |
| Poison I | 11.25 seconds |
| Nausea I | 15 seconds |
| Weakness I | 30 seconds |

`getProjectile` prioritizes a prepared tip, then the one stocked rocket volley, then ordinary ammunition. The rocket requires Fortify, an upgraded bow and a target beyond 6 blocks. Each rocket has three explosion entries. `PirateUpgrades.loaded` checks `CHARGED_PROJECTILES` before clearing a prepared tip. Multishot copies share one preparation.

## 5. Weapon sequences and controlled lightning

Intentional six-tick swaps preserve the actual crossbow, its charged contents and partial loading work. Target-specific aim resets. The ordinary melee cooldown continues.

| Plan | Behavior |
| --- | --- |
| Water / melee chain | Use a separate Riptide III trident without propulsion in water. Restore the axe after 20 dry ticks. A landed axe opener can lead to two or three trident thrusts at 20-tick intervals while reach and sight hold. |
| Short counter | Fire the crossbow, swap in the offhand storm trident, throw and restore the bow during its return. |
| Storm Volley | Store the charged bow, throw, restore it, aim for eight safe ticks, fire, reload while waiting, then throw again and fold arms for up to 30 ticks. |
| Assault | Main-hand storm trident and independent offhand crossbow. End within 300 ticks including drinks and casts, or earlier on target change, loss or physical distance ≤5. Speed II cannot force a false close-range exit. |
| Splash | At visible distances strictly between 5 and 12 blocks, roll 3% per eligible five-second check and 20% after a drink. Queue one opportunity for up to 40 ticks. Successful throws start a 600-tick cooldown. |

Splash selection is 75% Harming I and 25% Blindness I, Nausea I and Poison I together for up to 3, 6 and 5 seconds before splash falloff. `ThrownPotion` handles the actual splash.

**Storm trident.** This `ThrownTrident` subclass carries Loyalty I and Channeling III. Its first entity or block impact works indoors and in clear weather. The direct target receives one 14-point raw trident hit (8 + 6). Other eligible enemies within three blocks receive 6 indirect magic damage. Client event 61 displays a visual lightning bolt. The server skips vanilla Channeling, avoiding duplicate lightning, fire and block changes.

The weapon returns after impact or a flight exceeding 60 ticks. The Pirate catches it directly. Player pickup is disabled. The owner verifies the projectile UUID and generation. An unresolved projectile reserves its slot for 200 loaded owner ticks before invalidation and replacement. A late projectile from an old generation cannot strike or restore another weapon.

**Existing mixins.** This expansion adds no Pirate-specific mixin. `PirateCrossbowMixin` and `PirateProjectileDamageMixin` still apply the +2 bonus to tagged direct crossbow damage, including eligible rockets. `PirateShieldMixin` can count a blocked storm trident because it extends `AbstractArrow`. Piercing bypasses that produce no block give no credit. `PirateVexMixin` still manages marked summons. Ally checks cover projected Multishot paths, piercing and impact areas, but movement after release can still change who is hit.

## 6. Persistence, loot and verification

- **Saves.** `eld_pirate.Adaptive` version 1 stores upgrade pacing and stages, weapon UUIDs, tip and rocket state, stowed stacks, Fortify status, cooldowns and flight identity. Equipped stacks remain under vanilla equipment data. The weapon marker is `eld_pirate_weapon`. Reload clears transient histories and plans, restores normal hands and retains committed changes and spent spell timers.
- **Loot.** A qualifying player kill gets one 2% roll for a single eligible upgraded axe or crossbow, chosen equally when both qualify. Looting does not increase this roll. Charged ammo is removed. Temporary tridents do not drop. Ordinary equipment retains vanilla handling.
- **Client.** The renderer uses the additional synced `POSE` value for thinking, trident preparation, recoil and catching. `UPGRADE` reuses spellcasting with distinct release particles. `FORTIFY` reuses the bottle pose.
- **Diagnostics.** Read `action` alongside `step` and `age`. Check `lastMagic`, `source`, `resolved` and the actual gear tiers together. Reaching the release tick alone does not establish a successful upgrade.

~~~mcfunction
/summon pp_legendarydungeons:pillager_pirate ~12 ~ ~
/tag @e[type=pp_legendarydungeons:pillager_pirate,sort=nearest,limit=1] add pirate_trial
/eld combat inspect @e[tag=pirate_trial,limit=1]
/data get entity @e[tag=pirate_trial,limit=1] eld_pirate.Adaptive
~~~

[Deterministic tests][tests] cover upgrade odds, legal spell opportunities, distance streaks and separate opponent evidence. This summary was checked against source only. Builds, tests and gameplay were not run for this handoff. Prioritize actual enchantment behavior, reloads during swaps or throws, client lightning and rare loot in the [manual trials](pillager-pirate.md).

[entity]: ../../../common/src/main/java/porker/pp_legendarydungeons/entities/PillagerPirate.java
[entities]: ../../../common/src/main/java/porker/pp_legendarydungeons/entities/
[registration]: ../../../common/src/main/java/porker/pp_legendarydungeons/setup/PillagerPirates.java
[renderer]: ../../../common/src/main/java/porker/pp_legendarydungeons/client/PillagerPirateRenderer.java
[tests]: ../../../common/src/test/java/porker/pp_legendarydungeons/entities/PirateTacticsTest.java
