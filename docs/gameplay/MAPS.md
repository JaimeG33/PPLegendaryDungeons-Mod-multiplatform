# Explorer maps and dungeon charting

## Finding a dungeon

New Sky Pillar Explorer Maps and Random Legendary Dungeon Maps start uncharted.
Hold one in your main hand and right-click a cartography table. No material is
consumed. Keep the map anywhere in your player inventory while you explore.
The table can be left immediately.

The destination search starts from the original loot location and dimension.
Returning home, passing the map to a friend, using another table or changing
dimensions cannot reroll it. A stored or dropped map pauses. A carried map
resumes automatically after pickup, login or server restart. If the search
fails, keep the item and use it on a table again to retry.

The finished item is a normal filled explorer map with a terrain outline,
a target X and player tracking. The approximate coordinates in the tooltip
are the map center. The X uses the structure's locate position. Random maps
also show the group and identified destination. Existing completed maps
need no conversion.

## Other maps

Research outposts, miscellaneous structures and outside structures remain
immediate. Their random maps keep the structure identity from the first
search. Other dedicated explorer maps continue to use vanilla map generation.
The inventory pass adds descriptions every 40 ticks. Previously issued and
third-party random maps without a known target retain the older lookup fallback.

Sky Pillar is the only active legendary dungeon destination. Crystal Caves
and Kyogre's ruins remain unreleased. See the [map metadata guide](../development/MAP_METADATA_JSON_SCHEMA.md)
for adding a dungeon after its world generation is ready.

## Manual checks for maintainers

Use matching seeds, datapacks and discovery positions on Fabric and NeoForge.

1. Run `/loot give @s loot pp_legendarydungeons:maps/find_skypillar` and
   `/loot give @s loot pp_legendarydungeons:maps/random/find_random_dungeon`.
   Neither should search on acquisition. Travel far away and click a table
   with each. Check the same original destination, two map IDs, preview,
   tracking, X, rarity, descriptions, styling and approximate coordinates.
   Check normal cartography with another item.
2. Compare the same seed against the previous version in a separate world
   copy. Verify tower position, ceiling clearance, rotation, connected pieces
   and frozen adventurer placement. Check tower navigation before generating
   the destination by visiting it. Running a locate command first warms caches.
3. Move a chart between hands, drop, store, transfer, change dimensions,
   log out, restart and reload data while charting. Check one result per item
   even when repeatedly clicking. Test an unavailable destination and retry.
   Remove and restore a description via a test pack. The map must still work,
   and the restored text should appear once without replacing unrelated lore.
4. Check outpost chest and brush rewards, trader and cartographer offers,
   village loot and a frozen adventurer claim with a full inventory. Repeat
   with two players sharing a search, with and without Lootr. Verify independent
   claims wherever Lootr provides them and a single claim per armor stand.
5. Try all three ordinary random groups, including forest and swamp Torterra.
   Verify immediate maps, correct descriptions, no duplicate text and a legacy
   map after changing dimensions. Compare slow server ticks during acquisition,
   first charting and repeated requests. Enable debug logging for `[Maps]`
   timings separately from normal play measurements.
