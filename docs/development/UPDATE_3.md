# Update 3 | Dungeon registration and room rules

## 01 / What changes for players

### Returning to a dungeon
After startup, an unchanged controller can reuse the relationships already in memory. A room still reconnects to its live editor when its chunk loads. Unloading that chunk leaves the saved protection in place. A repeat visit can now avoid rewriting the saved configuration and rebuilding the same protected areas.

### Opening a world
The server still checks every saved zone once during initialization, including rooms whose controller chunks are unloaded. A location directory narrows the list of possible parents. The same three-dimensional distance test makes the final choice. This matters for underground floors that share horizontal coordinates.

### Completing a dungeon
The server keeps a list of the rooms linked to each dungeon. Completion, reactivation and changes to inherited restrictions refresh those rooms. A completed or disabled parent retains its links, so a nearby active dungeon cannot claim those rooms simply because the original owner is inactive.

### What the numbers mean
With 100 saved Sky Pillars and two zones each, one old parent registration could visit 200 zones and examine 20,000 parent records. A qualifying unchanged registration after startup now skips that work. This example counts operations. Timing and player-visible gains remain unmeasured.

### What stays separate
Maps, traders, AI, encounters, summon conditions, completion watches, world generation and Dig transformations retain their existing implementations. This update adds no recurring server task or forced chunk load. The extra directories use memory proportional to saved controllers and links.

## 02 / How the server finds a room

### One saved source of truth
DungeonRuleSavedData owns a temporary DungeonLinkIndex. It populates the index after reading the existing instance and zone lists. Additions, edits, relinks and deletions update the directory alongside the records. Keep future mutations inside the saved-data methods. The directories never go into the save file.

### Finding a parent
The index groups parents by dimension, preset, channel and 512-block horizontal cells. The zone anchor and configured range select candidate cells. Exact squared distance includes height and accepts the range boundary. Equal distances retain saved insertion order. Active-only lookups still filter by state.

### Finding affected rooms
New parents and changes to linking keys consider former children, nearby room anchors and waiting rooms. Anchors with ranges over 512 blocks get a separate pass. The server checks each actual radius before relinking. Removing a parent snapshots its children first so they can find a replacement or wait for a future parent.

### Recovery and unusual ranges
Before initialization finishes, registration takes the conservative path. Missing runtime agreement on a zone reload triggers a fresh resolution. Directory size discrepancies fall back to saved records for candidate queries. Parent searches above 4,096 blocks use the full collection. The any-preset recovery lookup remains unchanged.

### Code map
DungeonRuleManager coordinates lifecycle and active protection. DungeonZoneRecord compares facing, bounds, priority, linking settings and overrides. DungeonRuleSpatialIndex continues to answer local action checks. PerformanceDiagnostics records optional counters in the shared Architectury module.

## 03 / Building rooms for Adventure mode

### Protect the shape of each room
For Crystal Caves and future Kyogre rooms, use one dungeon parent with separate zones for rooms and connectors. Fit multiple boxes to an irregular room. Preview rotated placements and keep adjacent natural caves, ores and unrelated floors outside. Match dimension, preset and channel. Set the link distance from the zone anchor to the parent, including height.

### Set Gravel in the zone editor
Keep Breaking denied for protected walls and keep Placing denied. On the bottom row, cycle Gravel and press Save. Inherit follows that room's final Breaking decision. Allow lifts this mod's breaking restriction for ordinary Minecraft gravel. Deny restricts that gravel even in an otherwise breakable room. Compact buttons use I, A and D.

### Keep exceptions local
Use Allow only in selected secret or Dig areas. It covers all ordinary gravel in the box, including naturally occurring gravel. Prefer a smaller zone with higher priority if only a corner needs it. At the highest shared priority any applicable denial wins. Avoid equal-priority overlaps between different dungeon owners at encounter points.

### Preserve the Adventure route
A player must be able to walk through after Dig without mining or placing anything. Keep a continuous supported path with at least two blocks of headroom. Use air or burst along the route. Put falling gravel to the side and check the full column above the walkway. Test after settling and reloading.

### Vanilla permissions still apply
Allow does not grant Adventure-mode mining permission. Optional digging still needs an appropriately permitted tool. The existing dungeon_allowed_breaks tag runs first. Leave ordinary gravel out of that tag to preserve room control. Loose Rubble retains its existing exception. Suspicious Stone and suspicious gravel receive no new exception.

## 04 / Existing worlds and release checks

### Upgrade safely
Back up the complete world with the server stopped. Use a copy for the first upgrade and match mod versions across clients and server. No regeneration, controller replacement or migration command is required. Keep the original backup for rollback. Older versions cannot enforce a newly configured Gravel override.

### Save compatibility
The save key pp_legendarydungeons_dungeon_rules, instance IDs, zone IDs, completion states and watch data stay intact. The zone-only Gravel decision appends bits 18 and 19 to the existing integer. Missing bits mean Inherit. Explicit block data uses Rule_GRAVEL_BREAKING inside RuleOverrides. Existing fields retain their positions.

### Check old and new dungeons
On Fabric and NeoForge, revisit one active and one completed Sky Pillar. Verify upper and lower restrictions, editor previews, unloaded anchors and a second restart. Complete and reactivate one copy. Confirm the neighboring copy stays independent. Check a normal Rayquaza completion watch and guard membership.

### Challenge the links
Place a zone before its parent. Add a nearer match, change its channel, disable it, then remove it. Verify reassignment only when appropriate. Try tied parents, stacked floors, negative coordinates, exact range limits and a custom long range. Check exceptions on both sides of room boundaries without operator bypass.

### Check the Dig room
The swapped floor-three prototype uses a 7 by 6 by 11 affected box. Six entrance stones at local Z 9 fall outside it. This update preserves that layout. Check each rotation and mirror for an unobstructed passage after gravel settles, with no tools. Confirm only the intended rooms allow optional gravel removal with an eligible tool.

## 05 / Measuring the result

### Enable diagnostics
Add -Dpp_legendarydungeons.performanceDiagnostics=true to the server JVM options or the single-player game's JVM options. Restart and look for [ELD perf] in logs/latest.log. Remove the option and restart to turn it off. The default is off.

### Make the comparison fair
Use separate copies of the same save before and after the update. Keep loader, pack order, player count and travel route fixed. Compare startup, first visits, revisits after chunk unload and completion separately. Wait for the roughly 60-second reporting interval. Record server tick spikes separately from accumulated work.

### Read the counters
savedParents and savedZones describe world size. parentRegistrations and zoneRegistrations count calls, including editor refreshes. newParents, newZones, changedParents and changedZones separate new records from configuration edits. skippedParents and skippedZones count reused registrations after initialization.

### Look for the intended result
On an isolated unchanged revisit, skips should increase with little or no zoneRefreshes or parentComparisons. registrationMs sums time inside registration calls. stateChanges and stateMs describe explicit completion and reactivation refreshes. The startup bootstrap timer covers initialization. Other activity can contribute to the same interval.

### Release status
Source and saved template inspection only. Builds, automated tests, gameplay, upgrade behavior and timings remain unverified. Treat unexpected loss of protection, incorrect ownership, a blocked Dig route or a completed dungeon becoming active as release blockers. Keep a copy of the affected save and logs for investigation.
