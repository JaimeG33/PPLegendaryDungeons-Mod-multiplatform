# Datapack Map Metadata

Functional-map descriptions and random-map resolution metadata are loaded from
server-data resources under:

```text
data/<namespace>/wtrader/map_targets/
data/<namespace>/wtrader/map_groups/
```

The folders are scanned recursively and reload with `/reload`.

## Map target

A target supplies the reusable destination name and description used by both a
dedicated map and a random map that resolves to the same structure.

```json
{
  "id": "pp_legendarydungeons:ancient_battles/gvk/island_1",
  "display_name": "Ancient Battle Island",
  "description_lines": [
    {
      "text": "A remote island tied to an ancient clash between powerful forces of land and sea.",
      "color": "gray",
      "italic": false
    }
  ],
  "structure_tag": "pp_legendarydungeons:random/specific/ancient_battle_gvk_island_1",
  "groups": [
    "pp_legendarydungeons:misc"
  ],
  "aliases": [
    "ancient_battle_gvk_island_1"
  ]
}
```

Fields:

- `id`: Stable metadata ID. Built-in entries normally use the concrete
  worldgen structure ID, but this is a naming convention rather than a loader
  requirement.
- `display_name`: Destination heading shown when a random map identifies the
  target.
- `description_lines`: Reusable lore lines. Supported optional styling fields
  are `color`, `bold`, and `italic`.
- `structure_tag`: Specific structure tag used by random-map resolution.
  Required when `groups` is not empty.
- `groups`: Random-map group IDs this target joins. This is additive across
  datapacks; an addon can join an existing group without replacing its file.
- `aliases`: Optional legacy IDs or shorthand values accepted from existing map
  item custom data.

The actual map item name remains in the map loot table's `set_name` function.

## Map group

```json
{
  "id": "pp_legendarydungeons:misc",
  "display_name": "Random Strange Structure",
  "description_lines": [
    {
      "text": "This map points toward one of the smaller strange structures.",
      "color": "gray",
      "italic": false
    }
  ],
  "aliases": [
    "misc"
  ]
}
```

Targets join a group from their own `groups` array. Group files intentionally
do not contain a complete target list, preventing addon datapacks from needing
to replace a built-in group merely to add one destination.

## Functional-map custom data

Dedicated map:

```json
"minecraft:custom_data": {
  "pp_gimmick": "map_lore",
  "pp_map_target": "pp_legendarydungeons:ancient_battles/gvk/island_1",
  "pp_coords_revealed": false
}
```

Random map:

```json
"minecraft:custom_data": {
  "pp_gimmick": "random_map_lore",
  "pp_random_map_group": "pp_legendarydungeons:misc",
  "pp_coords_revealed": false,
  "pp_random_map_resolved": false
}
```

Legacy bare IDs remain supported through the built-in `aliases` arrays.

## Generating a map

Start with `minecraft:map`. Apply the existing name, rarity and custom data
functions first. Use this ELD function **last** so later components cannot
replace the search origin or recorded structure ID.

```json
{
  "function": "pp_legendarydungeons:prepare_map",
  "destination": "pp_legendarydungeons:skypillar_tag",
  "dungeon": true,
  "skip_existing_chunks": false,
  "search_radius": 50,
  "zoom": 2
}
```

The decoration is always the vanilla target X. Zoom defaults to 2 and accepts
0–4. The search radius defaults to 50 and accepts 0–100. Random-spread
placements use rings of placement regions. Each region spans the structure
set's spacing in chunks.

With `dungeon: false`, the function performs the vanilla generator lookup
immediately and keeps both coordinates and the selected structure ID.
Retain the existing skip setting for each table. With `dungeon: true`, set
`skip_existing_chunks` to false. The result is an unstackable
`pp_legendarydungeons:uncharted_dungeon_map`. The item records the original
dimension, loot origin, destination tag, zoom and radius. Use the loot table
to obtain a usable chart. A bare item from `/give` lacks these settings.

For a future underground Overworld dungeon, register world generation first.
Provide one structure with one random-spread placement per dungeon destination
tag. Set its metadata target's `structure_tag` to that tag, add the
`pp_legendarydungeons:dungeons` group, and add the dedicated loot table and
offer. Give each random dungeon a separate weighted entry in
`maps/random/find_random_dungeon` with its own destination tag and matching
`pp_random_map_resolved_target`. Keep the category name generic. The loot
roll chooses once. The search uses structure starts, so no surface-height
assumption is required. The explorer preview remains a surface outline.
Multi-structure dungeon tags and other placement algorithms leave a retryable
chart. Existing Crystal Caves resources are dormant.

## Search and recovery

The common server queue visits at most eight candidate steps or up to 32
preview rows across the server per tick. Its 2 ms target is soft. Individual
storage reads, structure checks and ticket scheduling can overrun it. After
45 ms of prior tick work, the queue yields except for a small step once per
second. Structure-start futures are polled without waiting. The latest search
checkpoint is saved every 32 rejected candidates and at success. After a pause
up to 31 checks may repeat and unfinished previews are redrawn.

Each pending check holds its own temporary ticket at `STRUCTURE_STARTS`.
An unavailable, interrupted or timed-out chunk retries at the same candidate
after 20 and 40 ticks. An invalid tag or unsupported placement fails directly.
The method, expert, workstation and retry count belong to the carried item
under `pp_chart_work`. They are excluded from the shared search cache key.

Identical active requests share work. Up to 64 successful results are cached
per server session, with independent saved maps for each item. Server stop and
metadata reload clear jobs and cached results. The ordinary random tables and
charted maps keep `pp_map_structure` for matching against each target's tag.
Missing or ambiguous metadata retains the working map and coordinates.
`pp_map_text_pending` lets the inventory pass replace provisional lines when
the definitions are restored, without repeating a structure search.

New self-charted maps store their original map ID in `pp_chart_hidden_origin`.
The saved `pp_target_x` and `pp_target_z` remain available while the tooltip
shows an expert hint. The inventory scan honors this marker even during
metadata recovery. Expert improvements replace the two translated hint lines,
preserve other lore and remove the marker. The overworld saved data
`pp_legendarydungeons_chart_rewards` records original IDs that have received
an upgrade reward, including upgrades through copied or locked maps.

## Legacy random-map retries

An unresolved map receives up to three attempts:

1. Normal locate radius argument of 32.
2. Six seconds later, a one-time saturated doubling to 64.
3. Six seconds later, the same doubled radius; it is not doubled again.

The saturating doubling returns `Integer.MAX_VALUE` instead of overflowing if a
future base radius is ever greater than half the integer maximum. Pending state
is stored on the item so moving slots, logging out, or restarting does not cause
rapid repeated locate calls.

After the final failure, the map receives the generic group description,
available coordinates, and `Specific destination could not be identified.`
