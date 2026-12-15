# Floor 3 secret room • Dig prototype

Open the crystal-dig-secret-room checkout. In a disposable world use a structure block in Load mode with integrity 1.0. Paste this ID without a file extension.

```text
pp_legendarydungeons:dungeon/specific/crystal_caves/rooms/floor3/secrets/cave_base_dig_test
```

The copy occupies 17 × 12 × 13 blocks. Leave the east side (+X when unrotated) open. Set the template origin two blocks below the surrounding ground block so the entrance floor at local Y=2 is flush with it. Keep the exterior clear at (17,3,5) for the dust hint and Pokémon sightline. The original two jigsaws remain visible in a direct load. No entity loading or jigsaw generation is needed. No pool selects this copy.

## Manual checks on Fabric and NeoForge

1. Verify the solid 7 × 6 wall, with 24 deepslate, 14 cobbled deepslate and four smooth basalt faces. A Pokémon without equipped Dig should leave it intact.
2. Send out your idle, healthy Pokémon with equipped Dig within four blocks of the dust. After 30 ticks expect 42 entrance bursts, 356 openings and 106 vanilla gravel placements. Stand outside until the gravel settles. Some blocks can remain supported or pile up in the passage. Bring a shovel.
3. Reload the whole copy at full integrity after the collapse settles or place a fresh copy elsewhere. With a Pokémon already out, bring it to the dust and right-click the wall with an empty main hand. Check that a second activation does nothing, including after a save and reload.
4. Try a rotated or mirrored copy. The dust should stay outside the wall. Confirm the far side excavates and nearby unrelated stones remain intact. For a conflict check, place a second controller covering the same targets. Neither should excavate until the conflict is removed.

Test outside protected dungeons. Vanilla gravel remains subject to the existing block-breaking rules. This prototype does not authorize gravel mining in protected locations.

## Builder settings

The original room uses directional dimensions and a four-block activation distance. For independent, rotation-aware stone and Pokémon areas, see [Two independent boxes](D.md#two-independent-boxes). Neither override is required for this room.

The controller replaces one deepslate floor block at (16,2,5). Its facing points **into** the room. Depth includes the controller plane at distance zero and extends 15 blocks forward. HalfWidth extends six blocks on each side. The local bounds are X=1–16, Y=1–10, Z=−1–11. Keep the extra side column clear of other event 1 stones in groups 1–3. Keep chunks within 16 horizontal blocks of the bounds loaded for conflict checks. Ordinary controllers retain their radius setting.

Operator presets for this room follow. Place the controller with the air block above and behind it clear. For the patterned entrance, use pick block on a face to copy its exact preset.

```mcfunction
/give @s pp_legendarydungeons:move_controller[minecraft:block_state={directional:"true",facing:"west"},minecraft:block_entity_data={id:"pp_legendarydungeons:move_controller",Event:1,Groups:7,Duration:30,Depth:15,HalfWidth:6,Below:1,Above:8}]
/give @s pp_legendarydungeons:suspicious_stone[minecraft:block_state={event:"1",group:"1",appearance:"deepslate",result:"air"}]
/give @s pp_legendarydungeons:suspicious_stone[minecraft:block_state={event:"1",group:"2",appearance:"cobbled_deepslate",result:"falling_gravel"}]
/give @s pp_legendarydungeons:suspicious_stone[minecraft:block_state={event:"1",group:"3",appearance:"smooth_basalt",result:"burst"}]
```

Use `deepslate_x` or `deepslate_z` for horizontal grain. The older `gravel` result still places stationary Loose Rubble.
