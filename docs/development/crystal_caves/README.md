# Crystal Caves prototype • maintainer handoff

The main branch includes the six prototype systems. The eight rubble detail templates use the new shared model. Their original NBT files are [archived outside the runtime resources](legacy_rubble/). Natural cave generation remains disabled.

## Client setup

Both development clients load Lootr 1.21.1-1.11.38.127 by default. Reload Gradle after changing the switches. Use `-Plootr_dev_enabled=false` for a run without Lootr. Fight or Flight defaults to off independently. Fabric still needs Cloth Config for Lootr. The loader scripts use local verified jars under each project's ignored `run/lootr-dev` directory when available and resolve the pinned Modrinth versions otherwise.

The pinned Fabric Lootr jar was built with Loom 1.14.7. While that version of Lootr is enabled, Fabric uses Loom 1.11's warning mode for dependency Loom versions. A "Mod was built with a newer version of Loom" message can still appear during a successful sync. This setting applies across the Fabric module. Turning off Lootr or changing its Fabric version ID restores the normal check. NeoForge is unchanged.

## First excavation

In a disposable area on either loader, leave three by three blocks of clear space on a solid floor. Place a pile in the center. The surrounding rocks and crystals are model geometry. Brush the exposed top of the central block.

```mcfunction
/give @s pp_legendarydungeons:crystal_rubble_pile
/give @s minecraft:brush
/give @s pp_legendarydungeons:crystal_rubble_pile[minecraft:block_entity_data={id:"minecraft:brushable_block",LootTable:"pp_legendarydungeons:dungeons/crystal_caves/dig_royal_rubble"}]
```

In Survival, expect one common or royal geode respectively. Use it away from the pile for treasure and salvage. Shared excavation leaves unlit rocks. A Lootr-converted pile stays lit and shows rocks only to players whose claim Lootr marks as opened. The first person to pick up the ejected item may differ from the person who brushed it. See [builder presets](A.md) and [multiplayer checks](F.md).

Gradle generates temporary inventory art during common resource processing. Suspicious Stone uses a checkerboard, and the move controller uses bedrock. Four geode images have red backgrounds. The two opaque rule icons have red frames. PNGs ending in `_legacy.png` are the original sources. To retire a red marker, add a final PNG at the same path without `_legacy`.

## First Dig passage

For exact passage dimensions and a separate Pokémon detection area, use the [controller box guide](D.md#two-independent-boxes). It includes a 10 × 2 × 5 example and rotation checks.

Use a clear area with no other controller nearby. Place the controller level with the floor, with air above it. Build a two-high wall one block in front of the controller using the first stone stack. Put the second stack at the edges, outside the walking route.

```mcfunction
/give @s pp_legendarydungeons:move_controller
/give @s pp_legendarydungeons:suspicious_stone[minecraft:block_state={appearance:"deepslate",event:"1",group:"1",result:"air"}] 8
/give @s pp_legendarydungeons:suspicious_stone[minecraft:block_state={appearance:"smooth_basalt",event:"1",group:"2",result:"gravel"}] 4
```

Send out a Pokémon with Dig or Rock Smash equipped within four blocks of the dust. Alternatively, with your Pokémon already there, right-click a marked stone with an empty main hand. Expect a 30-tick delay, an open path, stationary loose rubble at the edges and no PP cost. The controller is spent after success. Replace it in Creative before a repeat trial.

## Checkpoints

The base was `2fe62b2`. Each workstream received the master context in a separate agent and worked in an isolated checkout. D used C, E used C and D, and F used the merged A and B. No context compaction was observed on these steps. GitHub checkpoints use the branch prefix `codex/crystal-` plus the lowercase workstream letter.

| Step | Handoff | What to verify |
| --- | --- | --- |
| A | [Crystal Rubble Pile](A.md) | Model, center targeting, brushing, chunk reload |
| B | [Geodes](B.md) | Four tiers, Luck, inventory overflow, Ancient Keys |
| C | [Suspicious Stone](C.md) | Item presets, appearance, placement and pick-block |
| D | [Move controller](D.md) | Ownership, group mask, reach, conflicting controllers |
| E | [Dig](E.md) | Transformations, effects, protection and persistence |
| F | [Lootr](F.md) | Both loaders with conversion enabled, disabled and absent |

These are development checkpoints. A alone produces legacy fragments and D alone has no Dig action. Use the integrated branch for end-to-end checks. Record the loader, mod versions, commands and first unexpected behavior before adjusting settings. Future structure experiments must use separately named copies.
