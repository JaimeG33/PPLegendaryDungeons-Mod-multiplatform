# D — Environmental move detection and controller

Started from the master context and the C handoff. No context compaction, builds, automated tests or game launches. Structure and worldgen resources remain untouched. Corrected the C preset tooltip separators to ASCII.

## Builder setup

Place this solid, unbreakable deepslate controller flush with the floor, just in front of the wall. Keep the block above it clear. The default creative item works with every group on event 1. Custom settings require operator privileges.

```mcfunction
/give @s pp_legendarydungeons:move_controller[minecraft:block_entity_data={id:"pp_legendarydungeons:move_controller",Event:1,Groups:7,Radius:6,Duration:30}]
```

- Event selects channel 1–8. Groups is a bit mask, 1 for group 1, 2 for group 2, 4 for group 3 and so on. Add desired values together. Default 255 includes all eight.
- Radius selects a controller-centered cube of 1–6 blocks each way. Duration is 1–600 ticks. Only marked Suspicious Stone can participate.
- An eligible Pokémon needs equipped Dig, ownership by the interacting player, no battle or busy state and an unobstructed view of the air block above the controller within four blocks. No PP cost. Trigger via animated send-out or empty-hand right-click on an assigned stone.
- The controller uses the loaded chunk block entity index on demand. Keep all chunks within 12 blocks loaded for activation and completion, so overlapping controllers can be detected. Conflicting ownership prevents activation. Pending events retry unloaded areas and cancel if assigned states change. A spent controller stays as permanent flooring. Replace the controller in Creative for another trial.

## E integration

D deliberately leaves the wall intact until E registers a handler in common initialization via `EnvironmentalMoves.onDig((level, controllerPos, targets) -> ...)`. The controller delivers an immutable map of absolute BlockPos to original BlockState, validated again at completion. Return true after transformations and effects succeed. False leaves the controller available to retry. Avoid partial edits and never mutate the controller in the handler. C documents outcomes.

## Manual verification

On both loaders place the preset above and C's four sample stones. Confirm dust at the floor and the unavailable message on D alone. With E, exercise both triggers and verify group 4 remains untouched. Try a nearby wild Pokémon, another player's Pokémon, a blocked sightline, duplicate controllers, simultaneous players, recall after starting, a replaced target and a long delay with save/reload. Confirm only eligible starts succeed and the passage opens just once.
