# Crystal rubble for builders

Creative offers one lit, brushable Crystal Rubble Pile and one unlit, decorative Depleted Rubble Pile. Both have the same stone shell and a single center block for collision. Leave a 3 x 3 footprint on solid ground. The crystals and slabs are model geometry.

The creative pile defaults to Common. These presets give Common, Rare, Secret and Royal in order, followed by the empty decoration. Existing tier-specific block IDs are retained for saves.

```mcfunction
/give @s pp_legendarydungeons:crystal_rubble_pile
/give @s pp_legendarydungeons:crystal_rubble_pile[minecraft:block_entity_data={id:"minecraft:brushable_block",LootTable:"pp_legendarydungeons:dungeons/crystal_caves/dig_standard_rubble2"}]
/give @s pp_legendarydungeons:crystal_rubble_pile[minecraft:block_entity_data={id:"minecraft:brushable_block",LootTable:"pp_legendarydungeons:dungeons/crystal_caves/dig_secret_rubble"}]
/give @s pp_legendarydungeons:crystal_rubble_pile[minecraft:block_entity_data={id:"minecraft:brushable_block",LootTable:"pp_legendarydungeons:dungeons/crystal_caves/dig_royal_rubble"}]
/give @s pp_legendarydungeons:depleted_rubble_pile
```

When using a structure block, load `pp_legendarydungeons:dungeon/specific/crystal_caves/details/royal_rubble_pile` or its `details/arp/royal_rubble_pile` counterpart. The four filenames in each folder are `standard_rubble_pile1`, `standard_rubble_pile2`, `secret_rubble_pile` and `royal_rubble_pile`. Each preserves its original jigsaw and loot table. No entities are needed.

## Manual checks on both loaders

1. In a dark room, verify light level 8 at a fresh pile. Compare it with the unlit decoration. Check that the model has no duplicate slabs or sliced ore faces. The original 3 × 3 structure floors contain real ore blocks in both template sets. Expect none for Common, three emerald for Rare, two Dusk Stone for Secret and three diamond for Royal.
2. Without Lootr conversion, brush the center halfway, let progress reset, then finish. Expect one matching geode, no crystals and no emitted light. Verify that reloading the chunk leaves the same empty pile and brushing it again yields nothing.
3. Repeat with each tier and check that ordinary suspicious gravel still behaves normally. For converted piles, follow [the Lootr checks](F.md).
