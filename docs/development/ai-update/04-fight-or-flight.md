# Stage 4 — Optional Fight or Flight compatibility

[AI update plan](README.md) · Previous [Retaliation and friendly fire](03-retaliation-and-friendly-fire.md) · Next [Kyogre verification](05-kyogre-verification.md)

**Goal.** Preserve the Stage 2 and 3 decisions with Fight or Flight Reborn installed. Pirate Ariados must initiate even when wild aggression is off. Defender Gastly must ignore an innocent player even when the pack strongly favors aggression.

## 1. Bound the integration to the reviewed release

The earlier review covered 0.11.4 for [Fabric](https://modrinth.com/mod/cobblemon-fight-or-flight-reborn/version/5naP3DEQ) and [NeoForge](https://modrinth.com/mod/cobblemon-fight-or-flight-reborn/version/JjFTNeja). The project baseline is Minecraft 1.21.1, Cobblemon 1.8.4 and Architectury 13.0.8. Runtime compatibility remains unverified.

### First implementation pass

Fight or Flight is off by default. Enable it for a specific run with `-Pfight_or_flight_dev_enabled=true` to load the pinned 0.11.4 jar through Gradle. Each launch also includes the matching Cloth Config 15.0.140 build ([Fabric](https://modrinth.com/mod/cloth-config/version/HpMb5wGb), [NeoForge](https://modrinth.com/mod/cloth-config/version/izKINKFg)). The published Fight or Flight jars use Cloth Config's Auto Config classes during initialization. Reload the IntelliJ Gradle project to pick up these runtime dependencies.

Set `fight_or_flight_dev_enabled=false` in `gradle.properties` or pass `-Pfight_or_flight_dev_enabled=false` to the Gradle launch task to exercise the absent-mod case. On Fabric, Lootr also requires Cloth Config, so disabling Fight or Flight alone leaves Cloth Config available when Lootr is enabled. The production dungeon mod declares neither as a required dependency.

The conditional hooks check the installed version and the shipped method signatures before applying. For enrolled, unowned Pokémon they reject independent target claims, combat starts and panic decisions. They also suppress the reviewed automatic battle utility calls. Capture continues through Cobblemon's own rules when Fight or Flight would use its aggression check to veto a ball.

`/eld combat inspect` reports `backend=native` and the hook status. First verify startup on both loaders. Enter a world, send out and recall a starter, then let wild Pokémon spawn nearby. Fight or Flight may first load its combat utility during entity creation, so reaching the title screen covers only startup. After that, check an enrolled pirate initiating combat with wild aggression disabled and an enrolled defender ignoring an unprovoked player while an ordinary wild control still uses pack settings. Use the [Stage 2 species selectors](02-native-combat.md#first-in-game-pass) for inspection.

Optional melee and ranged execution, release and impact validation are pending. With `force_wild_battle_on_player_attack` enabled, the reviewed add-on's direct hurt hook can still consume a player hit even when the battle utility declines to start a battle. Keep that case open and verify both the battle request and actual health loss when integrating the direct hurt path.

| Installed state | Startup and runtime behavior |
|---|---|
| Absent | Load `NativeDungeonCombat` without resolving optional types, applying optional mixins or requiring a client add-on. |
| Reviewed release, expected hooks present | Enable scoped eligibility guards. Choose `FightOrFlightDungeonCombat` only for a permitted, verified attack. Keep guards active even when moves are disabled. |
| Unknown version or mismatched hooks | Skip incompatible hooks and optional moves, warn once with version and reason, and expose native fallback in `inspect`. Independent hooks may still interfere. Record compatibility as unverified. |

Use Architectury's optional mod lookup for `fightorflight` at initialization. Select optional mixins earlier using safe metadata and class resource checks without loading the targets prematurely. Check the actual loader-specific version strings and method descriptors, including Fabric remapping. A flag set in `LegendaryDungeons.init` may arrive too late.

Use a separate conditional configuration referenced by both loader manifests. Keep [the required common configuration](../../../common/src/main/resources/pp_legendarydungeons.mixins.json) strict. Isolate optional types from required signatures and static initializers. Detect capabilities once and share the adapter and policy in `common`. Avoid reflective searches per actor, per tick or on every datapack reload.

## 2. Prevent competing decisions between manager updates

The review found that disabling unprovoked aggression alone can leave replacement pursuit, melee, self-defense and panic tasks active. Increasing the manager update rate would still leave an interval for an unauthorized hit. Evaluate these intervention points in order, keeping only hooks needed to demonstrate the contract.

| Reviewed path | Proposed boundary and risk |
|---|---|
| [`FOFTargetClaims.tryClaim`](https://github.com/LyquidQrystal/fightorflight/blob/31c535faf92eb95044a91309edbaf9f89e16a1fc/common/src/main/java/me/rufia/fightorflight/utils/FOFTargetClaims.java#L53-L91) | Reject competing claims for enrolled actors before memory writes. Do not impersonate a player command. Observe existing claim calls for debug because querying priority can itself trigger cleanup. |
| `FOFPokemonAttackTask.sharedStartCondition` and [melee execution](https://github.com/LyquidQrystal/fightorflight/blob/31c535faf92eb95044a91309edbaf9f89e16a1fc/common/src/main/java/me/rufia/fightorflight/entity/ai/tasks/FOFPokemonMeleeTask.java#L21-L49) | Prevent independent attacks, pursuit, retreat and panic from taking over. A setter check misses a task that already holds a local target. Reuse the per-Brain association from Stage 2. |
| [`shouldFightTarget`](https://github.com/LyquidQrystal/fightorflight/blob/31c535faf92eb95044a91309edbaf9f89e16a1fc/common/src/main/java/me/rufia/fightorflight/utils/PokemonUtils.java#L61-L88) | Keep the add-on's 20-block test local to move availability. Continue native pursuit within the dungeon leash. Avoid a global return-value override that could also affect capture. |
| [Ranged release](https://github.com/LyquidQrystal/fightorflight/blob/31c535faf92eb95044a91309edbaf9f89e16a1fc/common/src/main/java/me/rufia/fightorflight/mixin/PokemonEntityMixin.java#L662-L708) | Compare the intended UUID with the accepted victim again. A new inherited target cannot inherit an old shot. |
| [Ball impact](https://github.com/LyquidQrystal/fightorflight/blob/31c535faf92eb95044a91309edbaf9f89e16a1fc/common/src/main/java/me/rufia/fightorflight/mixin/EmptyPokeBallEntityMixin.java#L33-L50) and failed-catch sensor | Bypass only the add-on's aggression veto for capture-allowed enrolled subjects. Preserve normal catch odds and all existing prohibitions. A failed attempt grants no target or anger. |
| [`pokemonTryForceEncounter`](https://github.com/LyquidQrystal/fightorflight/blob/31c535faf92eb95044a91309edbaf9f89e16a1fc/common/src/main/java/me/rufia/fightorflight/utils/PokemonUtils.java#L639-L669), direct hurt and projectile paths | Suppress automatic battle requests involving enrolled participants before dispatch. Preserve voluntary battles, legitimate overworld damage and Stage 3 attribution. |

Scope every change to an enrolled interaction. Recheck ownership and enrollment on each use after capture, Brain reconstruction or unload. Leave ordinary wild aggression, player commands, owned Pokémon, global settings and shared species data intact.

## 3. Execute one safe action

1. The controller validates the intended victim, chooses one backend and owns one cooldown. Share a short-lived action identity with the victim UUID and encounter. Never let both combat systems spend the same opportunity.
2. Respect `allow_fight_or_flight_moves` and the pack's wild combat, move and ranged permissions. Allow only reviewed single-target melee and direct ranged implementations whose side effects can be guarded. Verify move behavior individually. A move in the generated moveset alone proves nothing about its overworld execution.
3. When combat or a move is disabled, unsupported or beyond its usable range, resume native approach and melee. Never turn a range failure into an instant distant hit. Reject charges, area attacks, blasts, forced movement, hazards and unverified status effects before execution. The existing `DungeonExplosionMixin` filters vanilla block damage and cannot guarantee coverage of a custom explosion path.
4. Recheck at wind-up, release and every actual impact, including effects applied before damage. Cancel on target change, expiry, lost eligibility, suspension or reload. Once an action has started, never add a same-tick fallback strike. Retire pending callbacks and projectile context on all exit paths.

## Manual verification and regression risks

Use the [copy-ready species selectors from Stage 2](02-native-combat.md#first-in-game-pass) for backend inspection. If a same-species control is nearby, add a managed tag and an encounter filter as shown in the [Stage 3 commands](03-retaliation-and-friendly-fire.md#first-manual-pass).

Change one setting at a time from fresh defaults on each loader. Recreate subjects when options affect Brain construction. Record the effective server settings and the backend's reason for every fallback.

| Trial | Pass condition |
|---|---|
| Remove the add-on, restore the reviewed release, then try an unsupported version in a separate test setup. | Clean startup without the dependency. Supported guards activate on both loaders. Unsupported versions report reduced coverage once. |
| Toggle `do_pokemon_attack_unprovoked`, then disable `do_pokemon_attack`. Test bright and dark rooms and low health. | Pirates initiate in both settings. Gastly ignores innocent players. No unauthorized panic takeover. Disabled wild combat uses native attacks. |
| Toggle `wild_pokemon_can_use_move` and `wild_pokemon_ranged_attack` independently, then disable moves on the role. | One permitted attack and cooldown. No disallowed ranged, duplicate melee or destructive effect. |
| Acquire inside 20, separate to 21–24 within the leash, then approach again. Switch victim during wind-up and intercept a shot. | Pursuit continues, no stale transfer or allied hit. A valid later attack still works. |
| Toggle aggressive capture denial, failed-catch provocation and each forced-battle option. Try a permitted and forbidden profile. | A legal throw can start during faction combat. Failed catches create no hostility. Voluntary battle and capture cleanup still work. |
| Repeat beside a wild same-species control, an owned Pokémon and an unregistered mob. | Their pack behavior and player commands remain unchanged. No leaked association after capture or Brain replacement. |

**Exit when** the reviewed builds reproduce native relationships, demonstrate at least one verified melee and one direct ranged move, and pass all scope checks. Keep unsafe moves disabled. Record any missing demonstration as pending.
