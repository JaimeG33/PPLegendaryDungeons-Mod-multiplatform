# A · Crystal Rubble Pile

Built on 2fe62b2 in codex/crystal-a. No context compaction observed. Static review only. No builds, automated tests, Minecraft launches or edits to existing structure or worldgen assets.

## What changed

* The creative tab includes a single Crystal Rubble Pile. Its registered BrushableBlock uses vanilla gravel sounds, falling, brush progress, reset, item reveal, ejection and conversion to ordinary gravel.
* A narrow BlockEntityType.isValid mixin permits the vanilla brushable entity on this extra block. No custom entity loop, display entities or armor stands are needed.
* One baked model combines two slabs, three deepslate rocks, two amethyst clusters, a bud and a central brushable cube. The outer layout follows the retained detail templates. The middle rock is shortened to expose the gravel top through four dust stages. No terrain or ore foundation gets placed.
* This is the amethyst prototype. The decorative edges have no collision, drops or individual interactions. Leave a clear 3×3 footprint on solid ground to avoid clipping. Aim the brush at the top center.

## Manual checks for both loaders

Give yourself a pile or use the mod tab. A newly placed item carries the common archaeology table by default. A custom table can be supplied directly.

```mcfunction
/give @s pp_legendarydungeons:crystal_rubble_pile
/give @s pp_legendarydungeons:crystal_rubble_pile[minecraft:block_entity_data={id:"minecraft:brushable_block",LootTable:"pp_legendarydungeons:dungeons/crystal_caves/dig_royal_rubble"}]
/give @s minecraft:brush
```

1. Check the rock silhouette, crystal transparency and alignment on the floor. Inspect from several sides and across a chunk boundary.
2. Brush halfway, pause until reset, unload and return, then finish. Check item reveal, one reward and ordinary gravel left behind. Confirm another player cannot reclaim the shared reward. Breaking an untouched pile should grant no archaeology reward.
3. Substitute dig_standard_rubble, dig_standard_rubble2 and dig_secret_rubble in the command. A alone uses historical fragments. With B merged expect the matching geodes.
4. Confirm ordinary suspicious gravel and sand still brush correctly.

## Handoff for F

The block and item ID is pp_legendarydungeons:crystal_rubble_pile. The item supplies minecraft:block_entity_data with a vanilla LootTable. For /setblock supply LootTable explicitly. The block entity ID is minecraft:brushable_block. The block uses the vanilla dusted property and the model family starts at pp_legendarydungeons:block/crystal_rubble_pile. F must preserve this appearance and let Lootr handle individual excavation when enabled. Check that ordinary shared behavior remains when absent or disabled. No Lootr support is claimed by A alone.
