# ELD Pillager Pirate implementation handoff

## Adaptive expansion

Read this section first. It supersedes the baseline combat order, movement,
item handling and save details below. The living entity still owns all decisions.
The ship cabin captain now uses this mob and a separate `pirate_captain` profile on all three lives. The bow Evoker, other crew, spawn allowlist and decorative stand remain independent.

| New class in `entities/` | Responsibility |
| --- | --- |
| `PirateTactics` | Per-player accepted hits, ten-sample windows, handedness, elevation, retreat, Fortify and splash opportunities |
| `PirateUpgrades` | Upgrade selection, equipment IDs, spell pacing, enchantments, special ammo and progress |
| `PiratePlan` | Temporary equipment storage, swap timing, both hands, counters, Assault, ally preflight checks and recovery |
| `PirateTrident` | Registered `pirate_storm_trident` projectile, server hit and return, client strike event |

The server updates plan deadlines and player evidence even during exclusive
actions. After emergency drinks and first Speed, three consecutive far
windows plus ranged pressure qualify for Strong Turtle Master. Completion
requests ranged magic. A window needs seven of ten half-second samples at
12+ blocks (18+ for very far). Three accepted arrows or tridents in 300
ticks establish pressure. Three direct melee hits and a close window at
five blocks or nearer qualify the axe. Fortify resets after 600 idle ticks.

Each legal Vex or Fang start asks `choose` once. A successful roll starts
`UPGRADE` with the source spell's cooldown and duration. Revalidate at +20.
After a successful change, ordinary casts advance the chance from 0% to
25% to 50%. The initial chance is 50%. No separate upgrade clock exists.
An axe gains Sharpness II and Knockback I, then +3/+1 up to V/II. The bow
receives Multishot I, Quick Charge III and Piercing IV together. One prepared
tip then one combined volley can follow. Their level-I effects are Harming,
Levitation (160 ticks), Poison (225), Nausea (300) and Weakness (600).
Durations use custom arrow components. The one stocked three-explosion
rocket volley requires Fortify and the upgraded bow. Prepared tips take priority.

Swaps retain the real bow and partial load. Six-tick transitions reset aim.
Water or a landed axe opener can equip the Riptide III melee trident.
Ranged counters use a Loyalty I / Channeling III storm trident. A stored
charged bow can fire after eight safe aim ticks between two throws.
Assault uses both ranged hands for up to 300 ticks after five consecutive
very-far or ten total far windows plus pressure. Physical close range ends it.
Splash throws use 3% per eligible window or 20% after drinking, with a
600-tick cooldown. Harming I has 75% weight, otherwise Blindness, Nausea
and Poison last up to 3, 6 and 5 seconds respectively.

Storm impact uses a single 14-damage direct hit plus 6 damage to other
eligible enemies within three blocks. The client creates the visual bolt.
The server skips vanilla Channeling. A blocked thrown trident can count as
an owned arrow for shield memory. It never gets the crossbow damage tag.

`eld_pirate.Adaptive` version 1 adds weapon identities, stage and ammo
state, pacing, stowed stacks, timers and flight UUID/generation. A missing
projectile reserves its slot for 200 loaded owner ticks before invalidation
and replacement. A stale projectile cannot strike or return. Reload restores
the normal hands and clears plans, history and pending action choices.
Temporary weapons are excluded from loot. Player kills roll 2% once for one
eligible enhanced weapon, with charged ammo removed. Ordinary gear retains
vanilla handling. See the [manual trials][playtest] for verification.

## Baseline implementation

**Scope.** This describes the working-tree implementation of `pp_legendarydungeons:pillager_pirate` for Minecraft 1.21.1, Java 21, Fabric and NeoForge. The snapshot includes the melee and accuracy buffs and projectile bonus. The baseline commit `5635909` alone contains the earlier inert preview. Use the working files when comparing behavior. This is a source review. Compilation, mixin application and gameplay on both loaders still need verification.

**Start here.** [PillagerPirate.java][pirate] extends vanilla `Pillager`. Its `customServerAiStep()` owns combat decisions. Read [PirateMemory][memory] for target selection and adaptation, [PirateWeapons][weapons] for the two hands, [PirateSpells][spells] for summons and fangs, and [PirateTuning][tuning] for shared constants. Each Pirate has its own instances of the three stateful helpers.

**Identify the correct entity first.** The [ship event profile][event] named “Pirate Pillager” still creates `minecraft:pillager` with permanent Strength, Resistance and Speed I. The [dungeon summon allowlist][spawns] also uses vanilla Pillagers. The standalone custom mob has its own spawn egg and needs no dungeon encounter record. The decorative skeletal stand is a third, separate object. There is no captain subclass or captain-only damage check.

## 1. How the implementation evolved

1. The preview already had the custom entity, skin, geometry, spawn egg and skeletal stand. It forced `setNoAi(true)` on construction and load, registered no goals and skipped default equipment.
2. The combat prototype removed forced inactivity, retained vanilla `NoAI` handling and added a single server controller. The original guard examples inspired independent hand timing and exclusive actions. The Pirate pursues freely within range and heals at or below 20% of max health. There is no runtime `GuardCombat` dependency.
3. The balance pass raised base attack damage from 1 to 7, halved difficulty-dependent spread and added 2 damage to eligible crossbow impacts. The default iron axe now gives 15 raw melee damage instead of the prototype's 9.

### Registration and vanilla responsibilities

[LegendaryDungeons.init()][init] calls [PillagerPirates.register()][registration]. Architectury `DeferredRegister` registers an `EntityType` in `MobCategory.MONSTER` and two items. `EntityAttributeRegistry` starts with `Pillager.createAttributes()`. [ModCreativeTabs][tabs] exposes both items.

| Registry path under `pp_legendarydungeons` | Purpose |
| --- | --- |
| `pillager_pirate` | Living mob, base dimensions 0.6 × 1.95, scale 1.2, client tracking range setting 8 |
| `pillager_pirate_spawn_egg` | `ArchitecturySpawnEggItem` for the custom entity |
| `pillager_pirate_armor_stand` | `PillagerPirateStandItem` using Skeletal Armor Stands (SAS) |

| Vanilla class or interface | What ELD uses |
| --- | --- |
| `Pillager`, `AbstractIllager`, `Raider`, `PatrollingMonster` | Entity lifecycle, equipment, sounds, inherited ally rules and illager poses. The Pirate returns false for `canJoinRaid`, `canJoinPatrol` and `canBeLeader`. |
| `Mob`, `LivingEntity`, `FloatGoal` | Target, senses, look control, ground navigation, actual melee reach, swing, damage, effects and water floating. `registerGoals()` installs only priority-0 `FloatGoal` and skips the parent goal setup. |
| `Vindicator` and `AxeItem` | Vindicator supplies the balance reference. An equipped iron axe and vanilla `doHurtTarget` provide melee and normal shield disruption. |
| `CrossbowAttackMob`, `CrossbowItem`, `ItemStack` | Inherited Pillager crossbow support and vanilla loading/shooting. ELD schedules the hands and overrides `performRangedAttack`. |
| `EvokerFangs`, `Vex` | Vanilla entities spawned directly. ELD implements Evoker-style timing, formations, ownership and caps. |
| `Potions`, `MobEffectInstance`, `PotionContents` | Vanilla effects and display stacks. ELD implements Witch-style drink selection and animation. |

There are no Vindicator, Evoker or Witch goal instances, and no parallel vanilla Pillager ranged goal. Installing their goals alongside the controller would introduce competing target, navigation or item-use decisions.

### Spawn defaults

| Attribute | Value | Where it matters |
| --- | ---: | --- |
| Max health | 40 HP | The default healing threshold is 8 HP |
| Armor | 15 | Intrinsic armor, independent of worn items |
| Armor toughness | 5 | Intrinsic toughness, independent of worn items |
| Knockback resistance | 0.15 | Vanilla attribute |
| Movement speed | 0.40 | Navigation uses speed modifier 1.0 |
| Water movement efficiency | 0.60 | Vanilla water slowdown adjustment |
| Follow range | 32 | The controller separately checks `PURSUIT = 32` |
| Attack damage | 7 | The iron axe adds 8 before other modifiers |
| Scale | 1.2 | Shared with the stand's scale calculation |

`populateDefaultEquipmentSlots` assigns an iron axe to `MAINHAND` and a crossbow to `OFFHAND` and calls `setLeftHanded(false)`. The renderer consults actual handedness. Old preview saves can retain `NoAI` and empty hands. There is no migration. Use a fresh spawn for comparisons.

## 2. Server decision order

All timing below uses nominal 20 ticks per second. `Action.IDLE` means there is no exclusive action. A Pirate can be fighting, loading or aiming in that state. The separate diagnostic `mode` reports `idle`, `ranged`, `close` or `rush`.

| Order in `customServerAiStep` and `fight` | Decision |
| --- | --- |
| 1 | Rescan when requested, every five ticks, or when the current target becomes ineligible. Tick spell timers, owned Vexes, weapon cooldown and equipment identity. Update Speed II state, aggression and look direction. |
| 2 | If drinking or casting, call `advance` and return, including the completion tick. A new emergency waits for the action to finish. |
| 3 | Try unused healing, then fire resistance, then water breathing. These work without a target. |
| 4 | With no target, stop navigation, leave close mode and pause weapons. Otherwise try the first unlocked Speed II drink. |
| 5 | In `fight`, update close range and contact. If eligible, start Vexes before fangs. |
| 6 | Decide whether to path, then call `PirateWeapons.attack`. A repeat Speed II drink can start if neither hand attacked this tick, the Pirate is no longer swinging and the reuse conditions hold. |

`begin` stops navigation, pauses aiming, records the current target, resets elapsed time, synchronizes the action and plays the preparation sound. Movement from physics or floating may continue. No new attacks or reload progress occur during an exclusive action. Cooldowns and target scans continue. A higher-priority drink can start during a previous swing's recovery, while starting a spell requires `!swinging`.

### Enemy counting and target selection

[PirateMemory.scan][memory] counts enemies separately from choosing a single target. Candidates must be alive, in the same level, attackable, non-allied and within 32 blocks. `isAlliedTo` includes self, every `PillagerPirate`, Vexes with a Pirate owner, this Pirate's remembered Vex UUIDs and inherited allies.

- **Players.** Scan `ServerLevel.players()`. Exclude Creative and Spectator. Count players within 24 blocks, including players behind cover. Players between 24 and 32 blocks can be pursued without increasing the counter.
- **Other living attackers.** After `super.hurt` returns true, use `DamageSource.getEntity()` to identify a non-allied living attacker, including a projectile owner. Store each non-player UUID once with the most recent game time. An accepted hit requests a rescan. The check uses the return value of `hurt`, with no separate health-loss calculation.
- **Expiry.** Remove attackers after 300 ticks, on death or when the level cannot resolve them. Eligible remembered attackers count throughout the 32-block pursuit radius. Leaving range temporarily makes them ineligible.
- **Ranking.** Lowest score wins. For 100 ticks, recent non-player attackers score `age - 100`, favoring the latest. Players score squared distance plus 1,500 when hidden. Older attackers score 3,000 plus squared distance. The resulting order is recent attacker, visible player, hidden player, older attacker. A new target can replace the old one on any scan.

### Movement

During ordinary combat the Pirate pursues when out of melee contact and any of these hold — no sight, close mode, distance above 12 blocks, or no supported offhand crossbow. It requests `getNavigation().moveTo(target, 1)` every ten ticks while pursuing. Ranged plans can override this. `PirateMoveControl` releases vanilla's ground-dependent jumping state in water. A visible pursuit target supplies horizontal steering when the path runs out. Changing targets or entering or leaving water cancels stale steering without cancelling momentum or buoyancy.

### Patrol home

`PirateHome` captures the feet block at spawn or before movement on the first server tick for older saves and explicit-NBT summons. The post needs a sturdy upper face below and clear air for the scaled standing hitbox. If invalid, the Pirate looks up to five blocks along X/Z and four vertically, retrying around its current position every 40 ticks until it finds a post. A dimension change establishes a new post.

The saved `eld_pirate.Home` compound contains integer `X`, `Y`, `Z` and a `Dimension` string. Dungeon code should use `getPatrolHome()` (an optional feet position) and `setPatrolHome(BlockPos)` on the server. The setter returns false for invalid or unloaded posts and preserves the old value. It does not interrupt combat.

Idle Pirates select reachable destinations within six horizontal blocks of home. Beyond eight blocks or in water they try to return. A temporarily obstructed post allows a nearby fallback without moving the saved anchor. They wait if the home chunk is unloaded. Combat takes priority with no hard leash.

Enter close mode at 5 blocks or less and leave at 6 or more. Speed II or stronger forces close mode regardless of how the effect was obtained. Losing it clears the rush before normal distance checks resume. Actual melee contact requires both sight and `isWithinMeleeAttackRange`.

Water support combines `PathType.WATER` pathfinding malus 0, `FloatGoal` and water movement efficiency. It supports wading and floating. Diving, vertical pursuit and Drowned-style navigation remain future work.

## 3. Two-handed combat and damage

[PirateWeapons.attack][weapons] evaluates melee first, then the offhand. Both can attack on the same tick if the target survives the swing and all shot conditions hold. Vanilla damage immunity can still limit the resulting health loss.

**Axe.** At contact and zero cooldown, start a 20-tick cooldown, swing `MAIN_HAND` and call `doHurtTarget`. A blocked swing still spends the cooldown. The attack path works with the currently equipped main-hand item. Axe-specific shield disruption depends on that item.

| Unenchanted comparison | Base | Iron axe | Raw total |
| --- | ---: | ---: | ---: |
| Vanilla Vindicator | 5 | +8 | 13 |
| Current Pirate | 7 | +8 | 15 |

The axe modifier comprises 6 from the iron axe definition and 2 from the iron tier. These are pre-mitigation values. Health loss also depends on difficulty, target defenses, effects and enchantments.

**Crossbow.** `hasBow` explicitly checks `Items.CROSSBOW` in the offhand. Supporting other crossbow items would also require reviewing this check.

1. A living, visible target within 24 blocks allows loading. While unloaded and outside a swing, increment `load` toward `CrossbowItem.getChargeDuration` (normally 25 ticks). Call `ItemStack.releaseUsing` with accumulated use time to let vanilla load the stack.
2. `pause` clears aim, target identity for aiming and the visual charge percentage. Partial `load` stays on the helper, and loaded ammunition stays on the stack. Replacing the offhand stack by reference clears partial progress. A fresh entity load also starts with zero partial progress.
3. Once charged, trace a straight segment from the Pirate's eyes to the target's bounding-box center. Search the enclosing `AABB` expanded by 1 block and test allied living hitboxes inflated by 0.3. Intersections reset aim. This is a line check, so it cannot guarantee that spread, arcing shots or splash damage will miss allies.
4. Require 20 valid aiming ticks on the same target. Loss of sight, invalid range, ally obstruction, a target change or an exclusive action resets aim. A loaded crossbow can aim during a swing. With a standard uncharged bow and no interruptions, the first shot takes 25 loading ticks plus 20 aiming ticks.
5. `performRangedAttack` verifies the charged offhand, calls `CrossbowItem.performShooting` with velocity 1.6 and then `onCrossbowAttackPerformed`. The `distanceFactor` argument is unused. The accuracy change reduces random spread and leaves vanilla trajectory calculation intact.

| Difficulty | Vanilla spread | Pirate spread |
| --- | ---: | ---: |
| Easy | 10 | 5 |
| Normal | 6 | 3 |
| Hard | 2 | 1 |

`spread = (14 - 4 × difficultyId) × SPREAD_MULTIPLIER`. The current multiplier is 0.5. Lower values tighten grouping. Spread is independent of the 20-tick aim timer.

### Combat mixins

All four live in [mixin/pirate][mixins] and are registered in the common list of [pp_legendarydungeons.mixins.json][config]. The config is required and defaults to one required injection. Recheck the exact target methods on both loaders when updating Minecraft.

| Mixin | Injection point and behavior |
| --- | --- |
| `PirateCrossbowMixin` | `@Inject` at the head of `CrossbowItem.shootProjectile`. Each projectile from a Pirate receives the entity tag `eld_pirate_crossbow`, including each Multishot projectile. |
| `PirateProjectileDamageMixin` | `@ModifyVariable` at the head of `LivingEntity.hurt` changes the positive float damage argument by `PROJECTILE_BONUS = 2.0` if the direct entity is a tagged `Projectile`. The victim still processes shields, armor and damage immunity. |
| `PirateShieldMixin` | `@Inject` at the `DamageTypeTags.IS_PROJECTILE` field access inside the accepted shield-block branch of `LivingEntity.hurt`. On the server, require a Pirate source. A direct Pirate increments melee. An `AbstractArrow` owned by that same Pirate increments ranged. |
| `PirateVexMixin` | Cancellable `@Inject` at the head of `Vex.tick`. On the first server tick, read the custom expiry tag and remove target-selection goals for marked summons. Discard expired summons. |

**Damage and shield credit have different rules.** The +2 is a flat increment to each qualifying damage call on a living victim. It does not change arrow velocity, arrow base damage, potion effects, fangs or Vex attacks. A damaging firework with the tagged rocket as its direct source qualifies, but a blocked rocket does not increment `RangedBlocks`. Arrow shield credit checks ownership independently of the shot tag. A raised shield alone, a miss or an arbitrary zero-damage hit gives no credit.

## 4. Shield adaptation and potions

`PillagerPirate.blocked` increments a lifetime counter and calls `PirateMemory.checkUnlock` immediately. Each enemy scan repeats that check. The total is `MeleeBlocks + RangedBlocks` across all opponents and encounters. Unlock requires a positive enemy count and a total at least equal to the current threshold.

| Enemies | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9+ |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Blocks required | 30 | 27 | 22 | 20 | 18 | 16 | 14 | 12 | 10 |

For example, 18 blocked swings and 5 blocked arrows give a total of 23. With two enemies, the Pirate needs 27. A third eligible enemy entering range drops the threshold to 22, so the next scan unlocks Speed II without another block. The unlock survives losing that enemy. With zero enemies, diagnostics show the fallback threshold 30 but unlocking is disabled.

`Action` maps each drink to a vanilla `Holder<Potion>`. Each takes 32 ticks (1.6 seconds). `advance` applies instant effects through `applyInstantenousEffect` and copies timed effects with `new MobEffectInstance(effect)`. Drinking uses the Witch sound and a client-rendered bottle. It consumes no inventory item and leaves both weapons equipped. Conditions are checked at selection time and the drink finishes even if the trigger disappears.

| Order | Action and vanilla potion | Trigger and result |
| --- | --- | --- |
| 1 | `HEAL` / `STRONG_HEALING` | Unused and health ≤ 20% of `getMaxHealth()` (8 HP by default). Instant Health II heals 8 HP up to max. Mark used only on completion. |
| 2 | `FIRE` / `LONG_FIRE_RESISTANCE` | Burning without Fire Resistance. Grants 9,600 ticks (8 minutes). |
| 3 | `WATER` / `LONG_WATER_BREATHING` | `isInWater()` without Water Breathing. Grants 9,600 ticks. Full submersion is unnecessary. |
| 4 | First `SPEED` / `STRONG_SWIFTNESS` | Target present, unlocked, never drank Speed II and no Speed II or stronger active. Grants 1,800 ticks (90 seconds). |
| 5 | Repeat `SPEED` | After a completed Speed drink, losing Speed II or stronger starts a 600-tick (30-second) wait. With a target and no active Speed II, retry after spells and weapon checks. No further blocks are required. |

A repeat drink can pause a partial load or reset an aim on a tick without an attack. The controller does not require cover. Reuse counts down while the Pirate's AI ticks, even outside combat.

## 5. Evoker-style spells

[PirateSpells.tick][spells] increments `fighting` while there is a target, capped at 160. No target resets it to zero. Switching targets without a gap preserves it. Initial delays and remaining cooldowns must both permit a cast. Timers continue during actions.

| Action | First eligible | Start range | Effect after start | Total action | Cooldown from start |
| --- | ---: | ---: | ---: | ---: | ---: |
| `FANGS` | 60 ticks | ≤ 20 blocks | 20 ticks | 40 ticks | 240 ticks |
| `VEXES` | 160 ticks | ≤ 24 blocks | 20 ticks | 100 ticks | 600 ticks |

Both require sight and no active swing. Vexes take priority when both are ready and there is capacity. `begin` spends the cooldown immediately. `advance` emits Witch particles, plays the Evoker cast sound on success and checks the original target by reference at tick 20. It must still be current, eligible, visible and within 24 blocks for **either** effect. Failure skips the effect and retains the action duration and cooldown. A fang target that moves past 20 blocks can pass this recheck while being beyond the line's reach.

**Fangs.** `bite` computes the horizontal angle toward the target at activation. At a distance below 3 blocks it attempts two rings, five fangs at radius 1.5 with delay 0 and eight at radius 2.5 with delay 3. Otherwise it attempts 16 fangs in a line at 1.25-block intervals with delays 0 through 15. `fang` skips unloaded chunks and scans down between the two elevations for a sturdy upper face, correcting for the collision shape above it. Each `EvokerFangs` receives the Pirate as owner. The 20-tick event spawns the fangs. Their actual bite follows vanilla timing.

**Vexes.** `summon` recalculates available slots up to three per Pirate. It tries random X/Z offsets from −2 to +2 and Y +1 in loaded chunks. It creates `EntityType.VEX`, calls `finalizeSpawn` with `MOB_SUMMONED`, sets owner, bound origin, target and limited life, then records successful spawns. Lifetime is 30–119 seconds with an absolute expiry in level game ticks.

- The Pirate stores `UUID → expiry`. The Vex stores the entity tag `eld_pirate_expiry=<gameTime>`. Each Pirate AI tick restores owner and target on resolved Vexes, including after reload. A Vex must be resolvable in the owner's level for this reconciliation.
- `PirateVexMixin` removes target-selector goals on marked Vexes through [CombatStateHolder][holder], which [DungeonMobPersistenceMixin][mobmixin] implements on `Mob`. Vanilla movement and attack goals remain. Ordinary unmarked Vexes retain their own target selectors.
- A resolved dead Vex frees a slot. An unresolved UUID reserves a slot until expiry. This prevents unloading from immediately granting extra summons. The Pirate and the Vex both enforce expiry. There is no explicit despawn-all hook on owner death.

## 6. Saves, client state and visuals

### Persistence contract

`addAdditionalSaveData` and `readAdditionalSaveData` call the parent methods and use a separate `eld_pirate` compound. Keep these names stable across versions or supply a migration.

| Key inside `eld_pirate` | NBT representation | Meaning |
| --- | --- | --- |
| `MeleeBlocks`, `RangedBlocks` | Ints | Lifetime shield counters |
| `Unlocked`, `DrankSpeed`, `HadSpeed` | Booleans | Permanent unlock, completed first Speed drink, previous Speed II-or-stronger state for expiry detection |
| `Healed` | Boolean | Consumed lifetime heal |
| `Reuse` | Int | Remaining repeat Speed wait in AI ticks |
| `Fangs`, `Summon` | Ints | Remaining spell cooldowns in AI ticks |
| `Vexes` | Compound | UUID strings mapped to absolute long expiry times. Invalid UUID keys are skipped. |

Vanilla saves equipment, charged projectiles on the crossbow, active effects and `NoAI`. The custom save omits live targets, attacker timestamps, enemy count, partial reload, aim, melee cooldown, engagement age and in-progress actions. On reconstruction the Pirate starts in `IDLE` and requests a scan. Interrupted spells retain spent cooldowns without replaying the effect. An unfinished healing drink has not spent its lifetime use and can be selected again.

### Renderer and synchronization

Both [Fabric][fabric] and [NeoForge][neo] client entry points call [PillagerPirateRenderer.register()][renderer]. Architectury binds an `IllagerRenderer<PillagerPirate>` with a custom `IllagerModel` and `ItemInHandLayer`. [The texture][texture] uses a 64 × 64 layout. `bake` reuses vanilla head, hat, body and legs and builds custom free arms, folded sleeves and shoulder trim with `ModelPart` geometry.

- `SynchedEntityData` carries two custom integers. `ACTION` is the `Action` ordinal and `CHARGE` represents visual charge from 0 to 100. Match enum order across client and server. `CHARGE` is not an ammunition check. A loaded but paused crossbow may display 0.
- `getArmPose` selects folded arms when idle without a target, neutral while engaged or drinking, attacking while swinging and spellcasting during spells. The model starts with vanilla `setupAnim`.
- For charging and aiming, `AnimationUtils.animateCrossbowHold` uses the offhand orientation. Custom rotations interpolate the load pose and restore the axe arm's swing when aiming overlaps melee. A drink raises the right arm and displays a temporary `PotionContents.createItemStack` bottle. Crossed arms and spells hide equipment.

### Decorative stand and its six mixins

[PillagerPirateStandItem][stand] extends `ArmorStandItem` and uses the SAS headed Pillager preset. A permanent `Attributes.SCALE` modifier with ID `pp_legendarydungeons:pillager_pirate` identifies the stand alongside its SAS body and corpse state. Matching by modifier ID avoids reskinning another stand with the same size. The stand and miniature use independent mutable model parts and share the Pirate texture. They run no Pirate AI.

| Side | Mixin in [mixin/pirate][mixins] | Purpose |
| --- | --- | --- |
| Common | `PirateStandPickMixin` | Overrides `ArmorStand.getPickResult` for matching stands. |
| Common | `PirateStandLootMixin` | Changes the armor stand drop in SAS `CorpseLoot.roll` to the Pirate item and merges recovered entity data, including Silk Touch recovery. |
| Client | `PiratePartsInvoker` | Invokes the SAS `CorpseModels.Parts` constructor for the custom model root. |
| Client | `PirateStandItemMixin` | Supplies `StandPreset.HEADED` to SAS `StandModels.preset` for this item. |
| Client | `PirateMiniatureMixin` | Substitutes Pirate materials in SAS `StandMiniature.render`. |
| Client | `PirateStandModelMixin` | Substitutes Pirate materials in SAS `SkeletonLayer.render` for matching placed stands. |

## 7. Working on the next change

| If changing… | Start with… | Check alongside it |
| --- | --- | --- |
| Stats, melee or wading | [PillagerPirates][registration] | Percentage-based healing, movement decisions, any saved attributes and actual held weapon |
| Targeting or group scaling | [PirateMemory][memory], [PirateTuning][tuning] | Distinct 24/32-block radii, retaliation priority and all unlock call sites |
| Hand timing, ammo or accuracy | [PirateWeapons][weapons], [PillagerPirate.performRangedAttack][pirate] | Actual charged stack, ally segment, renderer and both projectile mixins |
| New drink or spell | [PillagerPirate.Action][pirate] and [PirateSpells][spells] | Priority, start and completion, interruption, NBT fields and synced pose |
| Encounter integration | [DungeonCombatSpawns][spawns] and [event profile][event] | Decide which system owns targeting and navigation before enabling enrollment. The standalone controller currently selects its own target. |

Balance values are Java constants and literals. There is no dedicated Pirate configuration file. [PirateTuning][tuning] holds shared timings and multipliers. The controller still holds the 5/6-block switch, 20% heal threshold, cast lengths and several other decisions.

### Manual inspection

Follow [AGENTS.md][agents] and the [playtest guide][playtest]. Use a fresh entity in a disposable world. These commands require suitable permissions.

~~~mcfunction
/summon pp_legendarydungeons:pillager_pirate ~12 ~ ~
/tag @e[type=pp_legendarydungeons:pillager_pirate,sort=nearest,limit=1] add pirate_trial
/eld combat inspect @e[tag=pirate_trial,limit=1]
/data get entity @e[tag=pirate_trial,limit=1] eld_pirate
~~~

[CombatDiagnostics.inspect][diagnostics] delegates directly to `inspectCombat`. Read target, mode, enemy count, separate block totals, threshold, unlock, reuse wait, heal readiness, action, load, aim, spell cooldowns and Vex reservations. `/eld combat debug @e[tag=pirate_trial,limit=1] on` enables periodic server logging. Use `off` afterward.

For the balance pass, compare a fresh Pirate and a Vindicator with plain iron axes under identical conditions. Compare shot grouping across difficulties, then check a blocked arrow, an unblocked arrow and a damaging rocket. Use vanilla shooters as controls. Verify that a blocked arrow adds one ranged block, a rocket adds none and neither grants an extra melee count. For reload checks, compare `eld_pirate` before and after unloading, including with an active summon or interrupted cast.

[agents]: ../../../AGENTS.md
[init]: ../../../common/src/main/java/porker/pp_legendarydungeons/LegendaryDungeons.java
[registration]: ../../../common/src/main/java/porker/pp_legendarydungeons/setup/PillagerPirates.java
[tabs]: ../../../common/src/main/java/porker/pp_legendarydungeons/setup/ModCreativeTabs.java
[pirate]: ../../../common/src/main/java/porker/pp_legendarydungeons/entities/PillagerPirate.java
[memory]: ../../../common/src/main/java/porker/pp_legendarydungeons/entities/PirateMemory.java
[weapons]: ../../../common/src/main/java/porker/pp_legendarydungeons/entities/PirateWeapons.java
[spells]: ../../../common/src/main/java/porker/pp_legendarydungeons/entities/PirateSpells.java
[tuning]: ../../../common/src/main/java/porker/pp_legendarydungeons/entities/PirateTuning.java
[event]: ../../../common/src/main/resources/data/pp_legendarydungeons/event_mob_profiles/pirate_pillager.json
[spawns]: ../../../common/src/main/java/porker/pp_legendarydungeons/features/dungeon_combat/DungeonCombatSpawns.java
[mixins]: ../../../common/src/main/java/porker/pp_legendarydungeons/mixin/pirate
[config]: ../../../common/src/main/resources/pp_legendarydungeons.mixins.json
[holder]: ../../../common/src/main/java/porker/pp_legendarydungeons/features/dungeon_combat/CombatStateHolder.java
[mobmixin]: ../../../common/src/main/java/porker/pp_legendarydungeons/mixin/dungeon_mobs/DungeonMobPersistenceMixin.java
[renderer]: ../../../common/src/main/java/porker/pp_legendarydungeons/client/PillagerPirateRenderer.java
[texture]: ../../../common/src/main/resources/assets/pp_legendarydungeons/textures/entity/pillager_pirate.png
[stand]: ../../../common/src/main/java/porker/pp_legendarydungeons/items/PillagerPirateStandItem.java
[fabric]: ../../../fabric/src/main/java/porker/pp_legendarydungeons/ProfessorPorkersLegendaryDungeonsClient.java
[neo]: ../../../neoforge/src/main/java/porker/pp_legendarydungeons/neoforge/ProfessorPorkersLegendaryDungeonsNeoForgeClient.java
[diagnostics]: ../../../common/src/main/java/porker/pp_legendarydungeons/features/dungeon_combat/CombatDiagnostics.java
[playtest]: pillager-pirate.md
