# World event addon authoring

## Java integration foundation

The server-side contracts live in `porker.pp_legendarydungeons.api.worldevents`.
Access the services through
`WorldEvents.caravans()`, `WorldEvents.moveMarkers()` and
`WorldEvents.fishing()`, plus `WorldEvents.structures()` and
`WorldEvents.encounters()`.

Use dimension-aware `WorldEventTypes.Location` values and stable caller-owned
UUIDs or resource IDs to identify work across restarts. Operations are intended
for the server thread. Subscriptions implement `AutoCloseable` so integrations
can unregister listeners when stopping.

Integration storage is isolated under `IntegrationData` in the existing
per-level event saved data. Internal writes mark the data dirty. Existing event
keys and saves remain unchanged. Storage is internal to ELD.

### Integration examples

Call these methods on the server thread with a loaded server level.

```java
var caravans = WorldEvents.caravans();
var subscription = caravans.onResult(result -> {
    if (result.status() == CaravanApi.Status.SPAWNED) {
        // Advance the caller's own state using result.id().
    }
});
var result = caravans.request(level, new CaravanApi.Request(
        requestId, destination, null));
// Query caravans.result(level, requestId) after restart.
// Close subscription when the integration stops.
```

Use `moveMarkers().create` through `WorldEvents` with a unique instance UUID,
owner UUID, move event ID and dimension-aware location. The instance UUID is
also the interaction entity UUID. Subscribe to `onActivation` and remove
the marker when the caller no longer needs it.

Fishing profiles live under `fishing_influences`. Event actions
`start_fishing_influence` and `stop_fishing_influence` take the profile ID as
`id` and require a triggering player. The action offset supplies the origin.
The datapack instance is stable for the dimension, event position, player and
profile. Reusing an exhausted instance does not replenish its allowance.
Java callers can supply a fresh UUID and remote origin through `activate`.

The example profile is in
[`magikarp_variants.json`](../../examples/eld_world_events/data/eld_example/fishing_influences/magikarp_variants.json).
Fishing selection uses an explicit probability roll and falls back to the
native target when no alternative eligible Pokémon entry exists. Alternative
entries are selected by their base weights across available buckets. Verify
distribution and appearance in gameplay before relying on these rates.

### Permanent ships and encounters

```java
var ships = WorldEvents.structures();
var placement = ships.placeOnce(level, new StructureApi.Request(
        shipKey, ResourceLocation.parse("minecraft:shipwreck/with_mast"),
        researchOrigin, researchBounds, 32, 64, Rotation.NONE, 0));
var encounter = WorldEvents.encounters().prepare(level, new EncounterApi.Request(
        encounterId, shipKey, ResourceLocation.parse("eld_example:ship_captain"),
        ResourceLocation.parse("eld_example:ship_crew")));
// Inspect until CAPTAIN_READY, then dismiss or activateCombat.
```

Use the same ship key for players sharing a research structure. Placement
searches loaded water only and queues blocked searches for retry. A saved
placement is returned without touching the vessel. Interrupted placement
requires manual inspection and is never automatically repeated.

Encounter requests queue by ship. The captain and partially spawned crew
remain protected until combat activation finishes. Crew profiles use native
mob members and available saved deck anchors. Subscribe to `onDefeat` for
confirmed deaths. `recover` retires an abandoned encounter and schedules
cleanup of loaded or subsequently loaded members. Unloaded members never
count as defeated. Recheck the encounter state after restart.

The example mob profiles demonstrate `enchanted_equipment` alongside the
existing plain item ID equipment format.

[Installable examples and manual checks](../../examples/eld_world_events/README.md) · [Existing definitions](WORLD_EVENTS.md) · [WTrader tables](WTRADER_JSON_SCHEMA.md)

The loader recognizes object-valued triggers for addon events. Legacy string triggers keep their existing handler. A definition at `data/my_pack/world_events/cache.json` is referenced as `my_pack:cache`. All resource families use the same namespace convention. Datapacks can override matching files. Reload with `/reload`.

Save a `pp_legendarydungeons:world_event_controller` in a structure with block entity string `Definition` set to the event ID. Use a new ID if changing the meaning of saved progress. The dedicated post and outcrop have fixed IDs.

## Controller appearance and invisible sites

```mcfunction
/setblock ~2 ~ ~ pp_legendarydungeons:world_event_controller{Definition:"eld_example:howl_shrine",DisplayBlock:"minecraft:oak_log[axis=x]"}
/data merge block ~2 ~ ~ {DisplayTexture:"minecraft:block/amethyst_block"}
/data remove block ~2 ~ ~ DisplayTexture
```

The generic controller copies reinforced deepslate mining properties and drops nothing. It always has full-block collision. `DisplayBlock` selects a registered block and optional properties for its visual model. It defaults to the structure block appearance. Rendering does not copy inventories, special block entity data, biome colors, light emission or fluid simulation. For a cube with one sprite on all faces, set `DisplayTexture` to a block atlas sprite ID without textures/ or .png. It takes priority over the model. Modded assets must exist on the client.

For an invisible site, save a vanilla interaction entity with a single `eld_event=<definition>` tag. Include entities when saving and placing the structure. This example centers it in the block two blocks east of the executor.

```mcfunction
/execute align xyz positioned ~2.5 ~ ~0.5 run summon minecraft:interaction ~ ~ ~ {width:1.0f,height:1.0f,response:1b,Tags:["eld_event=eld_example:wheel_dig"]}
/eld event progress ~2 ~ ~
```

The entity registers on its first server tick. Its floored feet position provides the controller coordinates for commands, offsets, proximity and progress. Keep one controller per coordinate and leave the marker stationary. Teleporting it changes the active site. Existing progress stays at the old coordinate. Use F3+B to see its hitbox. It can receive right-clicks, occupies no block space and can be removed with a targeted kill command. Replacing it with a block at the same position and definition preserves progress.

## Move wheel

```json
{"trigger":{"type":"move","move":"howl","activation":"interact_or_wheel","radius":6}}
```

Use `wheel` to require the Pokemon interaction wheel or `interact_or_wheel` to also allow right-click on the controller. The server checks offers every ten ticks. Open the usual Shift + left-click menu on your own sent-out Pokemon. Each eligible move displays its localized name and Cobblemon type icon. The nearest eligible site wins for duplicate moves. Reopen the wheel after entering range or changing moves. Eligibility uses the equipped move, health, battle state, distance and line of sight to the block above the site. The server rechecks the selected Pokemon, event conditions and cooldown on use. Chance rolls occur on use only.

## Sound and particle actions

```json
{
  "actions": [
    {"type":"sound","id":"minecraft:entity.wolf.howl","volume":1,"pitch":0.9},
    {"type":"particle","id":"minecraft:end_rod","y":1,"count":24,"spread":0.6,"speed":0.03},
    {"type":"particle","id":"minecraft:happy_villager","target":"nearby_players","radius":12,"y":1},
    {"type":"sound","id":"minecraft:entity.player.levelup","target":"triggering_player"}
  ]
}
```

Use these in actions, on_completion or after_completion action lists. The target controls where the effect originates. Vanilla hearing distance and particle settings control who perceives it. The default `event` uses the controller center. The player targets use feet positions. `nearby_players` emits once per living non-spectator within radius (1 to 192, defaults to trigger radius). Nearby sounds can overlap. `triggering_player` skips contexts without a player. Integer x, y and z offsets from -192 to 192 apply to each origin.

Sound uses the blocks category. Volume defaults to 1 (0 to 16) and pitch to 1 (0.5 to 2). Particle IDs accept Minecraft particle command options. Count defaults to 12 (1 to 512), spread to 0.35 (0 to 32) and speed to 0.02 (0 to 10). A malformed particle is skipped and logged. Keep counts modest for repeating events.

## Event lifecycle

See [the cache](../../examples/eld_world_events/data/eld_example/world_events/ancient_cache.json) for an example. Specify an object `trigger` with a positive `radius` up to 192. A player must be nearby, alive and outside spectator mode. Use `scope` of `player`, `instance` (default), or `world`. Keep physical encounters instance-scoped.

| Trigger type | Evaluation |
|---|---|
| initialize | First eligible visit. With a cooldown it can repeat on later visits or while the player remains nearby. |
| move | Set move to the equipped move ID and activation to `proximity`, `interact`, `wheel` or `interact_or_wheel`. The triggering player must own the Pokémon. |
| interact | Right-click the controller with an empty hand. |
| daily | At a new Overworld dawn with an eligible nearby player. |
| interval | Supply interval in server ticks. |
| manual | Operator activation. |

Use a cooldown object containing unit and value. Ticks and seconds count running server time. Days and dawn count calendar boundaries. Sunset counts the transition at day time 12000. Omit cooldown for one-shot activation except interval events. While a group is active the event waits for completion. Its cooldown begins when completion is processed at the controller.

Conditions are ANDed. Nest arrays in `all` or `any`, or a single condition in `not`. Use type and value for chance (0–1), moon_phase (0–7), time (day/night), weather (rain/thunder/clear), dimension, biome, advancement, flag, tag or nbt. NBT accepts an SNBT compound matched against serialized player data. It cannot access arbitrary mod runtime fields. Use scoreboard with objective and numeric value for minimum scores, or comparison set to increased for a follow-up. The event_complete condition accepts a definition ID in value and relative x/y/z.

Each after_completion entry takes schedule with unit and interval, conditions, optional actions and rearm. Put an increasing scoreboard counter directly in its conditions array to remember victories at completion. A held boolean must be observed false before it can fire again. No external player data is consumed.

Sounds and particles play after the rest of their action list succeeds. Other actions execute in order at signed world offsets x/y/z. Loot, message, mob, pokemon and excavate follow the existing action conventions. Additional actions use id to reference a resource.

| Type | Resource or behavior |
|---|---|
| function | Minecraft function, permission level 2. Executor defaults to server. Use triggering_player or pokemon when the context exists. |
| set_flag | Set a boolean in this progress record. |
| trigger_event / reset_event | Target a loaded controller at the offset matching id. Active links cannot be reentered. |
| spawn_influence | Activate a spawn_influences resource. |
| spawn_caravan | Supply a legacy caravan definition in id and optionally a caravan profile in profile. Use destination nearest_village for a queued request to a previously discovered village. |
| spawn_encounter | Enroll an encounter_groups resource. |
| place_structure / restore_structure | Reference structure_events. Can be accompanied by sound and particle actions only. |

Use on_completion for follow-up actions. A failed action can suspend progress. Inspect it before resetting because earlier effects may already have occurred.

## Wild spawning

[Howl](../../examples/eld_world_events/data/eld_example/world_events/howl_shrine.json) references a spawn influence with an area, duration, priority, species_group and effects. Areas accept radius, box with horizontal radius and half-height, or explicit dimension. Optional biome ID or #tag and structure ID narrow positions. Structure membership uses loaded start bounds. Duration supports ticks, seconds, days, dawn, sunset and moon_phase (value is the phase). Equal profiles at one position refresh. Highest priority wins at each position, then saved key order.

Species groups contain entries with species, bucket, weight and optional insert, minLevel and maxLevel. In common, uncommon, rare, ultra-rare order, use the highest base weight among eligible details in the first matching bucket. Ties retain pool order. Add weight in the same bucket, average and promote one tier when rarer, preserve a more common entry. Explicit insert permits a new grounded entry if none is eligible, including when ordinary weather or time rules exclude it. This can intentionally broaden availability. It does not create a new rarity bucket. Default natural spawn caps still apply.

Effects use Cobblemon bait IDs, optional subcategory, chance and value. Example types include shiny_reroll, iv, level_raise, nature, typing and egg_group under cobblemon. Values use native effect semantics. Check actual weights with debug_spawn and confirm no changes outside the region, during fishing or at a Poké Snack.

## Caravans

The desert example demonstrates automatic weighted selection filtered by biome or #tag. Set automatic false for explicit use only. Supported fields include mount (existing enum name), cargo_loot_table, lead_selection_table, follower_selection_table, followersMin, followersMax, max_map_traders, llamas (0–4) and stay. Arrival chance, cooldown and spacing remain on the caravan event. An outstanding nearest-village request expires after 24,000 ticks. New requests for the same village replace earlier ones.

## Encounters and placement

Encounter group members use an offset array, type mob or pokemon, profile and optional behavior. Pokémon reference dungeon_pokemon_profiles. Mob profiles specify entity, name, equipment by slot, drop_chances, attributes by ID and effects with id, ticks and amplifier. Omit behavior for native mobs. Explicit managed behaviors support iron golem, Bogged, pillager, guardian and drowned. Use a role that permits combat outside dungeons. Set assist true on a group and use matching factions with friendly fire disabled. Assist searches within 32 blocks and only when idle.

Members default to required. Set required false for optional members or capture true for capture completion. Use defeats to set a threshold within the required members. Group completion is based on member identities. Forced completion forgets remaining members without despawning them.

Structure layouts accept up to 16 slots. Each has template, offset, optional rotation, mirror and encounter. Rotation and mirror use Minecraft enum names. The first slot is original. Subsequent placements cycle through the remaining slots. Set socket to a name to resolve the nearest loaded controller with Definition set to socket/name within 128 blocks, or search to a positive radius up to 64 for a bounded surface search. Ordinary offsets are world-relative. Preview before initialization estimates offsets. Saved origins take precedence afterward.

Safe placement requires replaceable blocks. Explicit overwrite permits ordinary player blocks to be replaced at template positions. It protects players, unbreakable blocks and stored inventories. Use existing_structure to capture the first unrotated footprint before enrolling the first crew. Otherwise the first template is placed. The runtime loader strips entities, structure markers and chest contents and rejects unsupported block entities. Keep controllers outside footprints.

## Multiplayer completion and recovery

For shared encounters, the player whose action starts the encounter is stored as `Initiator`. With automatic initialization this is the first eligible player processed. A completion function with `executor` set to `triggering_player`, an effect targeting that player or a linked event waits until the initiator is in range. Shared callbacks can finish with another player present. An older shared encounter missing its initiator suspends a personal callback to avoid paying an observer. Finish such encounters before updating if possible.

Use the following completion action for a contributor reward.

```json
{"on_completion":[{"type":"function","id":"example:grant_credit","executor":"contributors"}]}
```

The function runs at the event offset once per credited player online in the same dimension when completion runs. Use `@s` inside the function. Offline players and players elsewhere receive no queued reward. Credit includes tracked combat damage, direct player kills, winning trainers and eligible captures. The conditions `initiator`, `contributor` and `participant` refer to the initiating player, credited players and their union. Merely observing a fight grants no combat credit.

Encounter roster checks run before placement. After successful block placement, `PendingCrew` retains the group, orientation and origin until enrollment succeeds. A blocked spawn retries after 100 ticks when a player is nearby. Inspect with `/eld event progress X Y Z`. For a suspended crew, correct the underlying problem and use `/eld event reset X Y Z confirm` to resume without rewriting blocks. Existing reservations and the original encounter group ID remain. A failed multi-action list can have earlier side effects. Inspect before manually retrying. Minecraft block writes and arbitrary functions cannot be rolled back atomically.

Controllers and spawn influences use 64-block horizontal cells and exact range checks. Large influences over 512 blocks and dimension effects use a shared fallback. Wheel lookup failures pause the affected site for 600 ticks. A datapack reload clears the pause.

## Manual verification

Use the example README on both loaders. Check legacy events after an upgrade, inspect errors on reload, compare two players at the cache, repeat a guardian fight across a restart and confirm no shared aggro across groups. Compare weights before and after the Howl duration. For placement, block a slot with a filled chest and verify deferral. Test biome-specific caravan selection separately from the existing command. Run these checks in disposable worlds.


For multiplayer, let A start the guardians, B fight and C observe. Move A out of range before the last defeat. Check that a personal callback waits for A, while a contributor-only callback credits B and skips C. Restart with one survivor. For a pending crew test, place a solid block at an expected spawn point in a prebuilt ship, then clear it. Separately block a crew offset in a test template, inspect PendingCrew after placement and clear the obstruction. Verify that retry leaves edits to the deck intact. Compare server tick times with players spread across distant sites and gathered at one site.

## Ocean ships and SAS signals

Use a disposable open ocean on non-Peaceful difficulty. Run the following as an operator.

```mcfunction
/eld event place pirate_ship
/eld event place ocean pp_legendarydungeons:pirate_ship
/eld event signal_status <site-uuid>
```

The first two are equivalent. Each places a new site and prints its UUID and minimum coordinates. Placement searches loaded ocean 40-64 blocks from the executor. The site and ice remain indefinitely. Use the ELD placement command so the crew receives its site identity.

### Authoring another ship

Copy the pirate_ship layout under structure_events. Set template, rotation (Minecraft enum, default NONE) and waterline (local Y of the highest water block). Use a trusted template containing vanilla loot chests/barrels, stocked barrels, banners and SAS armor stands. Give each stand a pp_stopmotion sequence. Use one player_proximity checker and omit checker on followers. Stands with independent checkers stay outside that group.

The pirate template has an extra column on each side for ladders. Its event_origin of [1,0,0] keeps the earlier event coordinates relative to the original hull. All offsets below use that origin and rotate with the ship. With preserve_waterlogging enabled the template supplies the wet and dry states. Two dry_hold corners bound a one-time water check at lookout activation. Only existing water in that box can receive a temporary sponge. ELD removes its own sponges immediately.

SAS 1.2.0 provides individual triggers and reanimation. ELD supplies group membership per placement and these extensions in the pp_legendarydungeons namespace.

- Use activate_group before reanimate on the lookout. ELD starts the saved idle members by UUID, including unloaded members once they return. No follower proximity checks are required.
- Set cabin_door to the lower door block and give the cabin actor a checker of type pp_legendarydungeons:door_opened. It checks that location every four ticks for an open or missing dark oak door. The entrance scene assumes the door faces north before rotation.
- In stopmotion/pirates/evoker_entrance.json, door_stage uses distance along the outward axis, height relative to the threshold, face (in or out), open and kick. Kicks produce sound and debris even after the door is broken. The potion is a prop. The cabin entrance and revivals use `inherit: none` to retain the Pirate's default axe and crossbow.
- For reanimate use an explicit entity, inherit all and an npc object with initializer pp_legendarydungeons:dungeon_enemy and profile set to an event_mob_profiles ID. The initializer applies name, persistence, effects and Final Stand. Gear comes from the stand. Effects accept show_particles and show_icon, both defaulting to true.
- On one source actor add npc.signal and npc.patch as in the final step of stopmotion/pirates/evoker_entrance.json. The captain patch routes only the completed water ending through signal_world_event. Use drowning_signal for a single-life actor. The action flags the actor. Successful completion checks its victim UUID before starting the signal. Land completion closes the opportunity. No global SAS resources are replaced.
- Ordinary scs_dungeon_enemy markers can also use pirate_pillager, pirate_vindicator and pirate_evoker without a ship signal.

### Pirate death scenes

The captain patch extends SAS Final Stand. The cabin captain uses the 1.2-scale Pillager Pirate stand and starts with Life 1 in the death payload. On the first two land defeats, reanimation cancels pending rewards and creates a fresh Pillager Pirate. The entrance and both revivals use the pirate_captain profile for 600 ticks of Regeneration I and Resistance I. The revive_captain initializer passes Site, Signal and the incremented Life to the next body. The completion listener transfers the event to the replacement UUID. The initial launch records water contact and the remaining land poses check for water each tick. The crew_fall patch skips the partial rise for other pirates, including the bow evoker.

### Timed world events

Use a world_events definition with trigger type signal, radius and actions. The signal runner supports wait, sound, particle, lightning, thunderstorm, message, place_overlay and dungeon_pokemon. Lightning uses a visual bolt with vanilla thunder and impact audio. Thunderstorm sets world weather for the requested ticks if a storm is not already active. Particle actions can specify duration (1-1200 ticks) and interval (positive ticks). Repeated emissions run alongside later actions without a marker entity. Wait is specific to signal lists. Existing controller lists retain their original semantics.

```json
{
  "trigger": {"type": "signal", "radius": 64},
  "actions": [
    {"type": "lightning", "x": 4, "y": 3, "z": -5},
    {"type": "thunderstorm", "ticks": 6000},
    {"type": "wait", "ticks": 20},
    {"type": "sound", "id": "minecraft:entity.warden.sonic_charge", "volume": 3},
    {"type": "wait", "ticks": 30},
    {"type": "place_overlay", "id": "pp_legendarydungeons:pillager_pirates/ice_spike_1",
     "x": -8, "y": -1, "z": -2, "rotation": "CLOCKWISE_180", "damage": true}
  ]
}
```

Coordinates follow the template axes. An overlay uses the rotated template minimum and must omit air. Damage permits replacing matching original hull blocks. Keep block entities out of overlays. Obstructions delay placement. Dungeon_pokemon takes a dungeon profile ID and a water search radius up to 64. Subsequent sounds, particles and lightning originate at the successful spawn. Messages use the site's trigger radius. Timers pause while the origin is unloaded. A changed or missing timeline suspends pending work. Inspect Index, Remaining, Done and Suspended with signal_status.

### Manual checks

1. Place fresh ships with and without Lootr. Check the hold before and after activation, including three loot chests, seven loot barrels and six stocked barrels. Check that both patterned banners survive the starboard spike. Climb both ladders. The bottom two rungs should be waterlogged and the top two dry.
2. Approach the diamond axe in Survival from beyond 32 blocks. Expect eight enchanted crossbows, one diamond axe, two iron axes and the bow evoker. The cabin evoker stays dormant. Ship pillagers should return toward their posts beyond five blocks in combat or two while idle, including after a chunk reload. Confirm hidden Strength I, Resistance I and Speed I. A second nearby crew should stay idle until its own lookout triggers.
3. Open the dark oak cabin door. On another ship break it instead. Expect the stand to kick, walk out, drink, look toward a nearby player, roar, kick shut and reanimate once. A broken door must stay missing.
4. Defeat the cabin evoker three times on dry land. Expect a drink and visible permanent Regeneration I, then a second drink with a cough and five absorption points. Only the last defeat pays loot and XP. No storm should start. Check that the rest of the crew stays down after impact.
5. On fresh ships try water on each life and during drinking or standing up. Expect one drowning ending, one payout and no further revival. Other drowning pirates, including the bow evoker, must not trigger the sequence.
6. Count from the end of the water animation. Expect immediate lightning and stormy weather, a warning at tick 20, port impact at 50, starboard ice at 90, stern impact at 120 and level 70 Kyogre with another flash at 180. Look for five seconds of mist and two seconds of ice shards at each spike. Expect wood debris only at the port rail and the stern, where the spike crosses both keel and upper deck. Move clear of the ice if placement waits.
7. Repeat across unload/restart and with two players. Check for one spawn and one announcement. Confirm hostile behavior, normal battle suspension and cleared dungeon state after capture.
