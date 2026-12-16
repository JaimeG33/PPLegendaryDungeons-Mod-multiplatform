# Tidal Crystal

Find **Tidal Crystal** beside Crystal Heart in the mod's creative tab. This solid light-level-7 block is unbreakable in survival. Place it beneath a shaft of source water for an upward elevator.

## Building a lane

For an eastbound tunnel, put the crystal at the west end. Fill the row immediately east of it with water sources. Leave headroom for standing players. Use adjacent crystals to widen the stream.

```mcfunction
/give @s pp_legendarydungeons:tidal_crystal[minecraft:block_entity_data={id:"pp_legendarydungeons:tidal_crystal",Direction:"east",Range:128,Mode:"push"}]
/setblock 10 50 10 pp_legendarydungeons:tidal_crystal{Direction:"east",Range:128,Mode:"push"}
/data merge block 10 50 10 {Mode:"pull"}
/data merge block 10 50 10 {Enabled:0b}
/data merge block 10 50 10 {Enabled:1b,Direction:"down",Mode:"pull"}
```

The first two commands are alternative ways to create the lane. Replace the example coordinates with the crystal's position. The last command turns it into a ceiling elevator drawing swimmers up from below. Use Ctrl + pick block in creative to copy settings.

| Field | Default | Effect |
| --- | --- | --- |
| Direction | `"up"` | Water extends from the up, down, north, south, east or west face. Use lowercase strings. |
| Mode | `"push"` | Push moves away from the crystal. Pull moves toward it along the same lane. |
| Range | `64` | Horizontal source blocks, clamped to 1–128. Vertical paths ignore this setting. |
| Enabled | `1b` | Set to `0b` to turn off the current. |

Author directions in the original room's orientation. Structure rotation and mirroring transform horizontal directions automatically. The stored direction remains local to that room.

Only uninterrupted source water carries the current. Flowing water, waterlogged blocks, vanilla bubble columns and unloaded chunks end the path. The crystal must be in a ticking chunk. Allow up to five ticks after changing the water. The path leaves water intact.

Players, mobs including Pokémon, dropped items, XP and boats can ride a current. Living riders regain air while touching the stream. Swim sideways or sneak down to leave a horizontal lane. Opposing flows cancel and perpendicular flows combine.

## Manual checks on Fabric and NeoForge

Check all six faces with both modes, horizontal endpoints at 64 and 128, and a vertical shaft taller than 128. Block and reopen a lane, reverse it while swimming and remove the crystal. Check air, escape, boat handling and dropped items. Repeat with a second player, then reload the world and place a rotated and mirrored copy of the room.
