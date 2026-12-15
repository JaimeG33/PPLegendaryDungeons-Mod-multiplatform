# F · Lootr excavation

Merged A and B. No compaction observed. Static inspection only, no compilation, tests, game launch, or worldgen and structure edits.

## Integration

- The block tag `lootr:convert/gravels` adds all four Crystal Rubble Piles to Lootr's normal conversion candidates. The source is a vanilla brushable entity. Lootr handles conversion, table and seed transfer, claims, resets and brushing. No second claim store or required Lootr dependency.
- When Lootr converts the block, its own suspicious gravel occupies the center. An optional mixin marks Lootr brushables, and their normal update tags carry the matching pile ID for the four B archaeology tables. The client draws the baked pile's rocks and crystals around that center while Lootr handles the revealed item and opened appearance.
- The marker follows the table because replacement loses the source block ID. Any Lootr brushable with one of these four tables shows the shell. Arbitrary third-party tables still work as Lootr permits but lose the shell on conversion. A resource pack changing the model should keep the central gravel sprite as particle texture and the decorative faces unculled.
- Unconverted piles use A's shared vanilla behavior. Conversion can be delayed by chunk state, Lootr settings, exclusions or competing packs. Confirm conversion before testing with multiple players. Changing settings does not revert previously converted blocks. Actual item pickup still follows Lootr's physical ejection behavior.

Reviewed upstream mdg-1.21.1 [brushable adapter](https://github.com/LootrMinecraft/Lootr/blob/mdg-1.21.1/common/src/main/java/noobanidus/mods/lootr/common/impl/adapter/BrushableBlockEntityAdapter.java), [gravel conversion](https://github.com/LootrMinecraft/Lootr/blob/mdg-1.21.1/common/src/main/java/noobanidus/mods/lootr/common/impl/replacement/GravelReplacementProvider.java) and [brushable sync](https://github.com/LootrMinecraft/Lootr/blob/mdg-1.21.1/common/src/main/java/noobanidus/mods/lootr/common/block/entity/LootrBrushableBlockEntity.java). A version changing the class name or vanilla super calls may lose the overlay.

## Manual checks for Fabric and NeoForge

1. Without Lootr, use A's give commands and verify shared depletion. Repeat with fresh piles and Lootr conversion disabled.
2. With Lootr conversion enabled use fresh piles for all four B table IDs. Wait for conversion in fully loaded chunks. Inspect the targeted block via F3, reloading the chunk if needed. Check the center and crystal silhouette both immediately and after returning.
3. Have two players brush one at a time. Each should get a geode once under default non-refresh settings. Verify interruption, owner changes, rejoining, and restart do not duplicate claims. Confirm rewards follow B.
4. Confirm ordinary suspicious sand and gravel with unrelated tables do not show rubble. Watch for missing textures, clipping, flicker, or a disappearing shell when brushing.
