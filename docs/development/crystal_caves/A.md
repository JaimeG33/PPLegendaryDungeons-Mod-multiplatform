# A · Crystal Rubble Pile

Built on 2fe62b2 in codex/crystal-a. No context compaction observed. Static review only. No builds, automated tests, Minecraft launches or edits to existing structure or worldgen assets.

## What changed

* The creative tab includes four independently placeable piles. Each BrushableBlock uses vanilla gravel sounds, falling, brush progress, reset, item reveal, ejection and conversion to ordinary gravel.
* A narrow BlockEntityType.isValid mixin permits the vanilla brushable entity on this extra block. No custom entity loop, display entities or armor stands are needed.
* One baked model combines two slabs, three deepslate rocks, two amethyst clusters, a bud and a central brushable cube. The middle rock is centered at 110% scale to conceal the gravel through all four dust stages. The large bud points out from the east face. Rare, Secret and Royal show the template ore positions as thin emerald, Dusk Stone and diamond details. No terrain is replaced. Secret and Royal have a north-facing cluster and different rock offsets.
* This is the amethyst prototype. The decorative edges have no collision, drops or individual interactions. Leave a clear 3×3 footprint on solid ground to avoid clipping. Aim the brush at the top center.

## Manual checks for both loaders

Give yourself a pile or use the mod tab. The commands below give Common, Rare, Secret and Royal in order. Each item carries its own default archaeology table. The original common ID still works. Use the item for placement, since a bare /setblock bypasses item defaults.

```mcfunction
/give @s pp_legendarydungeons:crystal_rubble_pile
/give @s pp_legendarydungeons:rare_crystal_rubble_pile
/give @s pp_legendarydungeons:secret_crystal_rubble_pile
/give @s pp_legendarydungeons:royal_crystal_rubble_pile
/give @s minecraft:brush
```

1. Check the rock silhouette, crystal transparency and alignment on the floor. Inspect from several sides and across a chunk boundary.
2. Brush halfway, pause until reset, unload and return, then finish. Check item reveal, one reward and ordinary gravel left behind. Confirm another player cannot reclaim the shared reward. Breaking an untouched pile should grant no archaeology reward.
3. Repeat for each tier. Check the geode emerges through the cover during brushing. A alone uses historical fragments. With B merged expect the matching geodes.
4. Confirm ordinary suspicious gravel and sand still brush correctly.

## Lootr

See [F](F.md) for conversion and multiplayer checks. A custom `minecraft:block_entity_data` component with `id:"minecraft:brushable_block"` and `LootTable` overrides the item default. After Lootr conversion the appearance follows the selected table.
