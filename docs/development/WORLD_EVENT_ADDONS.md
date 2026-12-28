# World event addon authoring

[Installable examples and manual checks](../../examples/eld_world_events/README.md) · [Existing definitions](WORLD_EVENTS.md) · [WTrader tables](WTRADER_JSON_SCHEMA.md)

The loader recognizes object-valued triggers for addon events. Legacy string triggers keep their existing handler. A definition at `data/my_pack/world_events/cache.json` is referenced as `my_pack:cache`. All resource families use the same namespace convention. Datapacks can override matching files. Reload with `/reload`.

Save a `pp_legendarydungeons:world_event_controller` in a structure with block entity string `Definition` set to the event ID. Use a new ID if changing the meaning of saved progress. The dedicated post and outcrop have fixed IDs.

## Event lifecycle

See [the cache](../../examples/eld_world_events/data/eld_example/world_events/ancient_cache.json) for an example. Specify an object `trigger` with a positive `radius` up to 192. A player must be nearby, alive and outside spectator mode. Use `scope` of `player`, `instance` (default), or `world`. Keep physical encounters instance-scoped.

| Trigger type | Evaluation |
|---|---|
| initialize | First eligible visit. With a cooldown it can repeat on later visits or while the player remains nearby. |
| move | Set move to the equipped move ID and activation to proximity or interact. The triggering player must own the Pokémon. |
| interact | Right-click the controller with an empty hand. |
| daily | At a new Overworld dawn with an eligible nearby player. |
| interval | Supply interval in server ticks. |
| manual | Operator activation. |

Use a cooldown object containing unit and value. Ticks and seconds count running server time. Days and dawn count calendar boundaries. Sunset counts the transition at day time 12000. Omit cooldown for one-shot activation except interval events. While a group is active the event waits for completion. Its cooldown begins when completion is processed at the controller.

Conditions are ANDed. Nest arrays in `all` or `any`, or a single condition in `not`. Use type and value for chance (0–1), moon_phase (0–7), time (day/night), weather (rain/thunder/clear), dimension, biome, advancement, flag, tag or nbt. NBT accepts an SNBT compound matched against serialized player data. It cannot access arbitrary mod runtime fields. Use scoreboard with objective and numeric value for minimum scores, or comparison set to increased for a follow-up. The event_complete condition accepts a definition ID in value and relative x/y/z.

Each after_completion entry takes schedule with unit and interval, conditions, optional actions and rearm. Put an increasing scoreboard counter directly in its conditions array to remember victories at completion. A held boolean must be observed false before it can fire again. No external player data is consumed.

Actions execute in order at signed world offsets x/y/z. Loot, message, mob, pokemon and excavate follow the existing action conventions. Additional actions use id to reference a resource.

| Type | Resource or behavior |
|---|---|
| function | Minecraft function, permission level 2. Executor defaults to server. Use triggering_player or pokemon when the context exists. |
| set_flag | Set a boolean in this progress record. |
| trigger_event / reset_event | Target a loaded controller at the offset matching id. Active links cannot be reentered. |
| spawn_influence | Activate a spawn_influences resource. |
| spawn_caravan | Supply a legacy caravan definition in id and optionally a caravan profile in profile. Use destination nearest_village for a queued request to a previously discovered village. |
| spawn_encounter | Enroll an encounter_groups resource. |
| place_structure / restore_structure | Reference structure_events. Use as the sole action in a list. |

Use on_completion for follow-up actions. A failed action can suspend progress. Inspect it before resetting because earlier effects may already have occurred.

## Wild spawning

[Howl](../../examples/eld_world_events/data/eld_example/world_events/howl_shrine.json) references a spawn influence with an area, duration, priority, species_group and effects. Areas accept radius, box with horizontal radius and half-height, or explicit dimension. Optional biome ID or #tag and structure ID narrow positions. Structure membership uses loaded start bounds. Duration supports ticks, seconds, days, dawn, sunset and moon_phase (value is the phase). Equal profiles at one position refresh. Highest priority wins at each position, then saved key order.

Species groups contain entries with species, bucket, weight and optional insert, minLevel and maxLevel. In common, uncommon, rare, ultra-rare order, use the first eligible matching detail. Add weight in the same bucket, average and promote one tier when rarer, preserve a more common entry. Explicit insert permits a new grounded entry if none is eligible, including when ordinary weather or time rules exclude it. This can intentionally broaden availability. It does not create a new rarity bucket. Default natural spawn caps still apply.

Effects use Cobblemon bait IDs, optional subcategory, chance and value. Example types include shiny_reroll, iv, level_raise, nature, typing and egg_group under cobblemon. Values use native effect semantics. Check actual weights with debug_spawn and confirm no changes outside the region, during fishing or at a Poké Snack.

## Caravans

The desert example demonstrates automatic weighted selection filtered by biome or #tag. Set automatic false for explicit use only. Supported fields include mount (existing enum name), cargo_loot_table, lead_selection_table, follower_selection_table, followersMin, followersMax, max_map_traders, llamas (0–4) and stay. Arrival chance, cooldown and spacing remain on the caravan event. An outstanding nearest-village request expires after 24,000 ticks. New requests for the same village replace earlier ones.

## Encounters and placement

Encounter group members use an offset array, type mob or pokemon, profile and optional behavior. Pokémon reference dungeon_pokemon_profiles. Mob profiles specify entity, name, equipment by slot, drop_chances, attributes by ID and effects with id, ticks and amplifier. Omit behavior for native mobs. Explicit managed behaviors support iron golem, Bogged, pillager, guardian and drowned. Use a role that permits combat outside dungeons. Set assist true on a group and use matching factions with friendly fire disabled. Assist searches within 32 blocks and only when idle.

Members default to required. Set required false for optional members or capture true for capture completion. Use defeats to set a threshold within the required members. Group completion is based on member identities. Forced completion forgets remaining members without despawning them.

Structure layouts accept up to 16 slots. Each has template, offset, optional rotation, mirror and encounter. Rotation and mirror use Minecraft enum names. The first slot is original. Subsequent placements cycle through the remaining slots. Set socket to a name to resolve the nearest loaded controller with Definition set to socket/name within 128 blocks, or search to a positive radius up to 64 for a bounded surface search. Ordinary offsets are world-relative. Preview before initialization estimates offsets. Saved origins take precedence afterward.

Safe placement requires replaceable blocks. Explicit overwrite permits ordinary player blocks to be replaced at template positions. It protects players, unbreakable blocks and stored inventories. Use existing_structure to capture the first unrotated footprint before enrolling the first crew. Otherwise the first template is placed. The runtime loader strips entities, structure markers and chest contents and rejects unsupported block entities. Keep controllers outside footprints.

## Manual verification

Use the example README on both loaders. Check legacy events after an upgrade, inspect errors on reload, compare two players at the cache, repeat a guardian fight across a restart and confirm no shared aggro across groups. Compare weights before and after the Howl duration. For placement, block a slot with a filled chest and verify deferral. Test biome-specific caravan selection separately from the existing command. Run these checks in disposable worlds.
