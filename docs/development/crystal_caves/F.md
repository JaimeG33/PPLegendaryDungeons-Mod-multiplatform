# F · Lootr excavation

## Integration

- The block tag `lootr:convert/gravels` includes the shared pile and three legacy IDs. Lootr handles conversion, claims, resets and item ejection. Unconverted piles deplete globally.
- Lootr copies the `pp_crystal_rubble` property from a pile to the replacement. That property drives light level 8 regardless of who has brushed it. Ordinary Lootr brushables default to false.
- The client renders the shell using Lootr's own opened check, including any team sharing. A reset can restore the crystals. The decorative rock-only block has no loot and emits no light.
- Older conversions lacked the property. On sync the four original archaeology tables identify those piles for a deferred light update. A legacy Lootr brushable using one of those tables is indistinguishable from a converted pile. A legacy custom table cannot be recognized this way.

Reviewed upstream mdg-1.21.1 [brushable adapter](https://github.com/LootrMinecraft/Lootr/blob/mdg-1.21.1/common/src/main/java/noobanidus/mods/lootr/common/impl/adapter/BrushableBlockEntityAdapter.java), [gravel conversion](https://github.com/LootrMinecraft/Lootr/blob/mdg-1.21.1/common/src/main/java/noobanidus/mods/lootr/common/impl/replacement/GravelReplacementProvider.java) and [brushable sync](https://github.com/LootrMinecraft/Lootr/blob/mdg-1.21.1/common/src/main/java/noobanidus/mods/lootr/common/block/entity/LootrBrushableBlockEntity.java). A version changing the class name or vanilla super calls may lose the overlay.

## Manual checks for Fabric and NeoForge

1. Without Lootr, use A's give commands and verify shared depletion. Repeat with fresh piles and Lootr conversion disabled.
2. With Lootr conversion enabled use fresh piles for all four B table IDs. Wait for conversion in fully loaded chunks. Inspect the targeted block via F3, reloading the chunk if needed. Check the center and crystal silhouette both immediately and after returning.
3. Have two players with independent claims brush one at a time. After the first claim, only that player should see the bare rocks. Light should remain at 8 before and after both claims. Each should get a geode once under default non-refresh settings. Verify interruption, owner changes, rejoining, and restart do not duplicate claims. Confirm rewards follow B.
4. Confirm ordinary suspicious sand and gravel with unrelated tables do not show rubble or emit light. Watch for missing textures, clipping, flicker, or a disappearing shell when brushing.
