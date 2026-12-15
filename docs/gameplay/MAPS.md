# Explorer maps and dungeon charting

## Finding a dungeon

New Sky Pillar Explorer Maps and Random Legendary Dungeon Maps start uncharted.
Hold one in your main hand and right-click a table or an expert. No materials
or emeralds are required. Keep the map in your inventory while you explore.

| Who deciphers the map | How work starts | Tooltip | XP points |
|---|---|---|---|
| You | Use a cartography table | Hint to seek an expert | 55 |
| Wandering trader | Ask any available wandering trader | Approximate X and Z | 160 |
| Cartographer | Ask an available adult cartographer who can reach their claimed table | Approximate X and Z | 315 |

These fixed amounts take a player starting at zero XP to levels 5, 10 and 15 respectively.

A cartographer can help outside normal work hours while awake, safe and
available. Follow the floating map to see where they go. If they cannot reach
their table within about 30 seconds, clear the path or ask another expert.
Once they begin work, you can leave. Losing the table or expert after that
point does not change the reward or coordinate visibility.

The carried map glints while the request is active. Look directly at the
floating map above the table or expert for its status. Nearby players can
hear the work. Even a known destination takes about three seconds.

Take a self-charted map to either expert to reveal its saved estimate without
a second search. A trader adds 105 XP and a cartographer adds 260 XP. The player
carrying the map when work finishes gets the points. Copies can be deciphered
independently, but only the first upgrade of the original map or its copies
grants the extra XP.

The destination search starts from the original loot location and dimension.
Returning home, passing the map to a friend, using another table or changing
dimensions cannot reroll it. A stored or dropped map pauses. A carried map
resumes automatically after pickup, login or server restart. If a distant
chunk becomes unavailable, the search retries after one second and then two
seconds. After three unsuccessful attempts, use the map again to retry.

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
   tracking, X, rarity, descriptions, styling, expert hint and 55 XP each.
   Check that the estimate stays hidden after the inventory scan and reload.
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
6. Compare a fresh trader search (+160 XP) and cartographer search (+315 XP) with
   upgrades of two different table maps (+105 and +260 XP). Start at level 100
   with an empty bar and check each payout with `/experience query @s points`.
   Confirm no reward message appears. Verify the original map ID and estimate
   survive an upgrade. Try upgrading a copy after restart and check for zero
   additional XP. Try clicking the expert repeatedly during work.
7. Test a blocked workstation for 30 seconds, a broken workstation, a busy
   cartographer, a wandering trader without a table and a departing expert.
   Check trading still works with an ordinary item. With a second player,
   check the floating map, sighted label, glint, nearby sounds, removal on
   completion or pause, and simultaneous table and expert searches.
