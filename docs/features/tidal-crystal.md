# Tidal Crystals

Find **Tidal Crystal** and **Inverted Tidal Crystal** beside Crystal Heart in the mod's creative tab. A plain crystal faces you like a dispenser. Look down to make an upward elevator, up to make a downward jet, or west to send water east.

Mine with a pickaxe where dungeon rules allow it. The drop keeps the variant and clears all settings, including environmental power. In creative, Ctrl + pick block copies the settings, including the authored direction.

## Passing through a crystal

Both variants default to `PassThrough:1b`, including older crystals without this field. Players, mobs and items can pass through the cube or fall through its top. The full cube remains selectable for mining. Place a floor underneath if needed.

Toggle `pass_through` with the debug stick, or use these commands to give yourself a solid crystal and switch an existing crystal back to pass-through.

```mcfunction
/give @s pp_legendarydungeons:tidal_crystal[minecraft:block_entity_data={id:"pp_legendarydungeons:tidal_crystal",PassThrough:0b}]
/data merge block 10 50 10 {PassThrough:1b}
```

## Switching the current

| Variant | No power | Redstone, environmental input or both |
| --- | --- | --- |
| Tidal Crystal | On | Off |
| Inverted Tidal Crystal | Off | On |

Active crystals glow at light level 7. Inactive crystals darken and emit no light. The appearance indicates whether the outlets are enabled, even when there is no water.

The persistent `pp_environmental_input` byte acts like an extra switch. Try these commands one at a time with a crystal at the example coordinates. A powered lever keeps the crystal powered after the second command.

```mcfunction
/data merge block 10 50 10 {pp_environmental_input:1b}
/data merge block 10 50 10 {pp_environmental_input:0b}
```

Set `Enabled:0b` to suspend either variant regardless of power. Restore `Enabled:1b` to resume normal switching. Power changes preserve all outlet settings.

## Configuring outlets

This crystal draws swimmers toward its west face from 12 blocks away, pushes east for 96 blocks and sends a column upward. Give each face its own lane of source water.

```mcfunction
/setblock 10 50 10 pp_legendarydungeons:tidal_crystal{Direction:["west","east","up"],Mode:"push",Faces:{west:{Mode:"pull",Range:12},east:{Range:96}}}
```

To open all six outlets with the same settings, clear any overrides first. Skip the first command if there are none.

```mcfunction
/data remove block 10 50 10 Faces
/data merge block 10 50 10 {Direction:"all",Mode:"push",Range:64}
```

For an inverted crystal that pulls from all sides when powered, use the shared block entity ID `pp_legendarydungeons:tidal_crystal` inside the item component for either variant.

```mcfunction
/give @s pp_legendarydungeons:inverted_tidal_crystal[minecraft:block_entity_data={id:"pp_legendarydungeons:tidal_crystal",Direction:"all",Mode:"pull",Range:32}]
```

| Field | Default | Effect |
| --- | --- | --- |
| Direction | Toward player, or `"up"` for bare `/setblock` | One face, a list of faces or `"all"`. Use lowercase up, down, north, south, east and west. |
| Mode | `"push"` | Push moves away from the crystal. Pull moves toward it along the same lane. |
| Range | `64` | Horizontal source blocks, clamped to 1–128. Vertical paths ignore this setting. |
| Faces | `{}` | Override Mode or Range per local face. Unspecified values inherit the defaults above. |
| Enabled | `1b` | Master switch for all outlets. |
| PassThrough | `1b` | Set to `0b` for solid collision. Independent of power and outlet settings. |
| pp_environmental_input | `0b` | Additional power input retained across reloads. |

Changing `Direction` alone preserves overrides for later use. To restore inheritance for just the west face, use `/data remove block 10 50 10 Faces.west`. Existing single-face commands such as `/data merge block 10 50 10 {Direction:"east"}` still work.

Author directions and overrides in the original room's orientation. Rotating or mirroring the structure transforms outlets and their settings together. For example, a west-facing pull becomes a north-facing pull after a clockwise quarter turn.

Only uninterrupted source water carries the current. Flowing water, waterlogged blocks, vanilla bubble columns and unloaded chunks end the path. The crystal must be in a ticking chunk. Allow up to five ticks after changing the water. The path leaves water intact.

Players, mobs including Pokémon, dropped items, XP and boats can ride a current. Living riders regain air while touching the stream. Swim sideways or sneak down to leave a horizontal lane. Opposing flows cancel and perpendicular flows combine.

## Manual checks on Fabric and NeoForge

1. Aim a plain crystal in all six directions. Check both creative entries, pickaxe drops and fresh placement after mining a configured crystal.
2. Try the mixed example and block one lane. Check the other two stay active. Try all faces, horizontal limits of 64 and 128, and a vertical shaft taller than 128.
3. Test each variant with a lever, environmental power and both together. Remove one input at a time. Check the light, texture, bubbles and movement, then toggle Enabled.
4. Reload under power, check a legacy single-face build, and rotate and mirror the mixed example. Confirm a second player sees the same currents.
