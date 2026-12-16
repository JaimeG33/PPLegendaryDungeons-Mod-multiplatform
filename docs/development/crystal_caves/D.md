# D — Environmental move detection and controller

Started from the master context and the C handoff. No context compaction, builds, automated tests or game launches. Structure and worldgen resources remain untouched. Corrected the C preset tooltip separators to ASCII.

## Builder setup

Place this solid, unbreakable deepslate controller flush with the floor, just in front of the wall. Keep the block above it clear. The default creative item works with every group on event 1. Custom settings require operator privileges.

```mcfunction
/give @s pp_legendarydungeons:move_controller[minecraft:block_entity_data={id:"pp_legendarydungeons:move_controller",Event:1,Groups:7,Radius:6,Duration:30}]
```

- Event selects channel 1–8. Groups is a bit mask, 1 for group 1, 2 for group 2, 4 for group 3 and so on. Add desired values together. Default 255 includes all eight.
- Radius selects a controller-centered cube of 1–6 blocks each way. Duration is 1–600 ticks. Only marked Suspicious Stone can participate.
- An eligible Pokémon needs an equipped move accepted by the controller, ownership by the interacting player, no battle or busy state and a clear view of the dust. The default trigger distance is four blocks from the dust. No PP cost. Trigger via animated send-out or empty-hand right-click on an assigned stone.
- The controller uses the loaded chunk block entity index on demand. Keep the affected area plus 16 horizontal blocks on every side loaded so overlapping controllers can be detected. Conflicting ownership prevents activation. Pending events retry unloaded areas and cancel if assigned states change. A spent controller stays as permanent flooring. Replace the controller in Creative for another trial.

## Accepted moves

An unconfigured controller uses `Action:"excavate"` and `AcceptedMoves:["dig","rocksmash"]`. Existing passages inherit both. Use exact Cobblemon IDs. The first equipped match in list order determines the announcement. No attack input is required.

Stand on a fresh controller and choose one command. These change only the action and move list.

```mcfunction
/data merge block ~ ~-1 ~ {Action:"excavate",AcceptedMoves:["dig"]}
/data merge block ~ ~-1 ~ {Action:"excavate",AcceptedMoves:["rocksmash"]}
/data merge block ~ ~-1 ~ {Action:"excavate",AcceptedMoves:["rocksmash","dig"]}
```

An unknown action or empty list disables activation. Misspelled move IDs cannot match. Test each trigger on fresh walls with one move, neither move and both moves. Confirm the last preset announces Rock Smash when both are equipped. Reload the chunk to check settings persist. With overlapping input areas and distinct targets, verify the nearest eligible controller activates once.

## Two independent boxes

Both settings are optional. Set them on the controller block entity before saving the room as a structure. The game rotates both areas with the controller's `facing` and reflects them when mirroring the template. Leave `mirrored=false` in the original build.

| Setting | What belongs inside | Default when omitted |
|---|---|---|
| `AffectedBox` | Suspicious Stone on the selected event and groups. The clicked stone must also belong here. | Existing `Radius` cube or [directional passage](DIG_SECRET_ROOM.md) |
| `InputBox` | The block containing the Pokémon's feet, for either trigger. | Four-block sphere around the dust |

Both boxes start at an offset from the **controller block**, even when the dust is behind the wall. Author facing north. Positive X goes right, positive Y goes up, and negative Z goes forward. Sizes count blocks along positive local axes, including the starting block. Omitted offsets default to zero. A box may exclude the controller entirely.

Use plain integers for all six fields. Each size must be positive. Each end of every axis must lie within −16 through +16, inclusive, relative to the controller. Keep each box at or below 4,913 blocks (17 × 17 × 17). These limits keep the existing conflict search radius and maximum excavation workload. An invalid box disables the controller and logs its position. Inspect with `/data get block` and correct the settings before saving the room.

### Example with a 10 × 2 × 5 passage

Place a fresh default controller flush with the floor, then stand on top of it. Run these two commands without moving. Use the actual controller coordinates instead of `~ ~-1 ~` if working from elsewhere.

```mcfunction
/data merge block ~ ~-1 ~ {AffectedBox:{OffsetX:-4,OffsetY:1,OffsetZ:-5,SizeX:10,SizeY:2,SizeZ:5}}
/data merge block ~ ~-1 ~ {InputBox:{OffsetX:-1,OffsetY:1,OffsetZ:0,SizeX:3,SizeY:3,SizeZ:3}}
```

This scans 100 block positions for stones. The 3 × 3 × 3 input area starts above the controller and extends two blocks back toward the player. Keep the dust visible. The input box replaces only the Pokémon distance check. The send-out owner must still be within 16 blocks of the controller. The directional setting still moves the dust one block behind the controller.

Use `/data remove block ~ ~-1 ~ InputBox` or `/data remove block ~ ~-1 ~ AffectedBox` to restore either default independently. Edit idle controllers only.

Check these horizontal offsets from the placed controller in unmirrored copies. Y stays at +1 through +2 for stone and +1 through +3 for Pokémon.

| Facing | Stone X | Stone Z | Pokémon X | Pokémon Z |
|---|---|---|---|---|
| North | −4…5 | −5…−1 | −1…1 | 0…2 |
| East | 1…5 | −4…5 | −2…0 | −1…1 |
| South | −5…4 | 1…5 | −1…1 | −2…0 |
| West | −5…−1 | −5…4 | 0…2 | −1…1 |

On both loaders, place matching stones just inside and outside each edge. Save before activating, then load rotated and mirrored copies. Verify that only inside stones change. A north-facing left/right reflection across the X coordinate moves the extra column from X=5 to X=−5. Try both triggers with the Pokémon just outside and then inside the input area. Also try a box extending past four blocks, a blocked sightline, and a second controller whose affected area overlaps the same stones. Confirm the original [secret room](DIG_SECRET_ROOM.md) still opens with its existing settings.

## E integration

Common initialization registers `EnvironmentalMoves.registerAction("excavate", DigAction::excavate)`. Excavation is the only supported action and requires Suspicious Stone targets. The controller delivers an immutable map of absolute BlockPos to original BlockState, validated again at completion. Return true after transformations and effects succeed. False leaves the controller available to retry. Avoid partial edits and never mutate the controller in the handler. C documents outcomes.

## Manual verification

On both loaders place the preset above and C's four sample stones. Confirm dust at the floor and the unavailable message on D alone. With E, exercise both triggers and verify group 4 remains untouched. Try a nearby wild Pokémon, another player's Pokémon, a blocked sightline, duplicate controllers, simultaneous players, recall after starting, a replaced target and a long delay with save/reload. Confirm only eligible starts succeed and the passage opens just once.
