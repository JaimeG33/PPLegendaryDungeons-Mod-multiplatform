# Villagers and Wandering Traders

## Cartographer injections

The mod uses Architectury’s additive trade registry. It does not replace the vanilla trade map.

### Novice cartographer candidates

```text
Vanilla paper trade
Vanilla empty-map trade
Injected random misc map
Injected random research-outpost map
```

Vanilla selects two candidates. Other trade-injection mods can change the odds by adding more candidates.

### Master cartographer candidates

```text
Vanilla globe banner-pattern trade
Injected random dungeon map
```

With no other master cartographer additions, both are selected.

## Villager-only pools

```text
pp_legendarydungeons:villagers/cartographer/random_misc_map
pp_legendarydungeons:villagers/cartographer/random_research_outpost_map
pp_legendarydungeons:villagers/cartographer/random_dungeon_map
```

Each pool contains:

```json
"tags": [
  "villager_only"
]
```

Broad WTrader pool rolls skip these pools. The villager registrar requests them directly.

Current balance:

| Trade | Base emeralds | Variance | Secondary cost | Uses | XP | Multiplier |
|---|---:|---:|---|---:|---:|---:|
| Random misc map | 12 | -6 to +2 | 16 relic coins, -4 to 0 | 1 | 1 | 0.05 |
| Research-outpost map | 8 | -5 to +3 | 8 relic coins, -4 to 0 | 1 | 1 | 0.05 |
| Random dungeon map | 28 | -4 to +4 | 28 relic coins, -4 to +4 | 1 | 30 | 0.20 |

## Structure-spawned WTraders

Structure markers can request:

```text
rolled trader
profile-type trader
specific JSON profile
regular unmodified wandering trader
```

JSON profiles generate their complete offer list before the custom trader is finalized.

## Natural wandering traders

A mixin runs after vanilla generates a wandering trader’s normal offers. The service verifies that the trader UUID matches the one stored by vanilla’s natural spawner.

Default selection table:

```text
pp_legendarydungeons:vanilla_wtrader_spawns
```

Default odds:

```text
75 vanilla_wandering_trader
15 custom_no_map
10 custom_map
```

A custom profile is fully generated before the vanilla offers are cleared. Failure leaves the trader unmodified.

Preserved vanilla behavior:

```text
same entity
same llamas
same despawn timer
same wander target
same world tracking
```

Persistent tag preventing rerolls:

```text
pp_natural_wtrader_roll_complete
```

Custom natural-trader tag:

```text
pp_natural_custom_trader
```

## Pokémon caravans

Each successfully spawned natural wandering trader has one independent 10% chance
to get a mount in any biome. This replaces the old Copperajah biome allowlist.
The normal trade selection roll is unchanged. Structure markers and ordinary
Minecraft summons keep their existing behavior.

### Commands

Permission level 2 is required. Commands skip the 10% event roll and leave
vanilla's tracked trader UUID alone. All forms accept optional coordinates
at the end. Caravans include two llamas leashed to the mount by default.
Add `solo` before the coordinates to omit both llamas and their leads.

| Command | Mount |
|---|---|
| `/eld summon caravan` | Roll using the command source's biome |
| `/eld summon caravan solo` | Same roll without llamas |
| `/eld summon caravan copperajah` | Copperajah in any biome |
| `/eld summon caravan mamoswine solo ~5 ~ ~` | Mamoswine without llamas five blocks east |
| `/eld summon caravan donphan` | Command-only Donphan caravan with the normal trader loot |
| `/eld summon saddled donphan` | A wild Donphan with an empty blue saddle, no trader and no llamas |

Both Donphan commands also accept `donphant`. Only explicit commands summon
saddled Donphan. The natural spawner and both unnamed caravan commands
select exclusively between Copperajah and Mamoswine.

Coordinates only change the destination. Use `/execute positioned` to change
the biome used for selection. Natural events use the trader's spawn position.

### Mount odds

Read the first matching row. Percentages are conditional on a caravan attempt.

| Habitat or fallback climate | Copperajah | Mamoswine |
|---|---:|---:|
| Freezing, snowy, icy or tundra | 0% | 100% |
| Arid, savanna, badlands or desert | 100% | 0% |
| Other cold | 30% | 70% |
| Other hot | 70% | 30% |
| Temperate or unknown | 50% | 50% |

`CaravanBiomeSelector` reads Cobblemon's live habitat and climate tags and
common loader climate tags. Hills and highlands follow the local climate.
If no tags match, base temperature below 0.15 counts as freezing, below
0.5 as cold, below 1.0 as temperate and the rest as hot. Nonfinite values
use the even split. Weather and time of day do not affect this choice.

### Placement and interactions

The same generated mount is checked at the requested height, then one, two
and three blocks higher. Its full footprint must be clear through rider
height, inside loaded chunks and world bounds, with a dry drop of at most
three blocks to a collision surface. Gravity handles the landing. Failure
leaves a natural trader and its leads alone or cleans up a command summon.
The mount species is never rerolled to fit a smaller space.

On success the trader's llamas follow the mount, defend both mount and rider
and retain the trader's despawn timer. A trader reserves all seats until
release. Owned Mamoswine keep three seats. Donphan and Copperajah have one.

Both Donphan commands use `scale_modifier=2.0` in the trader spawn profile.
This is above the default 1.05 natural upper limit and stays with the Pokémon
after capture. Ordinary Donphan and existing saves retain their previous sizes.
The trader seat follows the torso so the rotating armor cannot carry the
rider around during a run. If a passenger update arrives before the client
has both entities, the client retries the missing caravan link for up to 20 ticks.

- Use an empty hand on the mount to trade from ground level.
- The assigned mount cannot be caught or challenged. Trader death releases
  it as a wild Pokémon with its chest and detaches the llamas. If the mount
  dies first, its llamas follow the surviving trader. Trader expiration removes
  the mount without loot.
- The trader locks the 27 cargo slots while mounted. After the trader dies,
  use an empty hand on the unoccupied wild mount to open the inventory.
  A wild defeat drops all remaining cargo and has a 15% chance to drop
  the saddle. Capture preserves the equipped saddle and all remaining cargo.
- Spawn profiles use `pp_legendarydungeons:wtrader/<species>`. The trader
  saddle rolls `pp_legendarydungeons:caravans/copperajah_trader` once at spawn.

### Poké Caravan Saddle

Players can equip Copperajah and Mamoswine. Donphan can only receive a
saddle through commands. Existing Donphan keep their saddles and cargo.
Only Creative players can open Donphan cargo, subject to the usual ownership
and rider checks. Owners can still remove an existing saddle via the cosmetic
slot with an empty hand to recover the item and drop the contents.

Craft in a 3×3 grid with six carpets of one color. Combine the saddle with
one dye anywhere in the grid to recolor it. All 16 variants share one icon.
The tooltip names the color and the equipped blanket shows it.

| Left | Center | Right |
|---|---|---|
| Carpet | Chest | Carpet |
| Carpet | Saddle | Carpet |
| Carpet | Chest | Carpet |

Use `/give @s pp_legendarydungeons:poke_caravan_saddle` for the default blue
saddle. Existing chests keep their inventory and use blue.

1. Put the saddle in the Pokémon's cosmetic item slot. The interaction wheel
   shows a chest icon only while the saddle is equipped.
2. Choose **Access Inventory** on the wheel. While riding, look down at
   the mount and right-click with an empty main hand. Only the owner can
   open an owned Pokémon's saddle. Recall and fainting preserve the cargo.
3. Remove or replace the saddle in the cosmetic slot. Cobblemon returns the
   saddle and the cargo drops at the Pokémon's feet. Riding works without a saddle.
   On first load or send-out, old saddles move into the slot. If another cosmetic
   occupies it, the old saddle and cargo drop beside the Pokémon.

### Manual checks on Fabric and NeoForge

1. Compare fresh `/eld summon caravan solo ~5 ~ ~` and `/eld summon caravan ~-5 ~ ~`
   summons. Check the rider while idle, walking down a block and trading.
   Verify both leads end at the mount on the default variant. If the rider
   flickers, check the server log for `[Caravan Trader] Server remount`
   to distinguish server recovery attempts from a possible rendering issue.
2. Save and reload. Confirm that offers, rider and chest survive. Kill the
   trader and confirm that the mount can battle and be caught. On separate
   summons check defeat, capture and killing the mount while the trader lives.
3. Craft and dye a saddle. Check that mixed carpets fail. Check the wheel before
   and after equipping through the cosmetic slot. Fill all slots, recall, send out,
   faint and revive. Check the blanket and contents. Ride in first and third
   person and have another player try the locked chest. Dismount and try
   swapping colors and removing the saddle. Check each cargo drop and icon.
4. Try a solid overhang that blocks all four heights. Verify clean failure. On a fresh summon,
   set the trader's `DespawnDelay` to 40 ticks and verify silent cleanup.
5. Check natural trader spawns across biomes. Mounted
   and walking traders should both use the same offer table.
6. In Survival, hit the mount and move behind it relative to the llamas.
   Check turning, pursuit and that spit crosses the mount without hurting it.
   Check ordinary trader defense and resumption of movement after trading.

7. Try both variants for each named species with and without coordinates.
   Compare the unnamed command in tundra, hills, savanna and badlands.
   Confirm repeated summons in cold, temperate, hot and unclassified modded
   biomes follow the table over a large sample. Neither automatic command
   should produce Donphan.
8. Put a one-to-three-block wall beside the target inside the mount footprint.
   Check the lowest clear height is used. Try a four-block wall and a deep
   drop. Both should fail without leftover entities.
9. Inspect the 16 blanket colors on both sexes, including shiny Pokémon.
   Verify trader legs clear the blanket while walking. Test player riding on
   Donphan, all three player seats on Mamoswine and a saved Copperajah caravan.
10. Summon several Donphan caravans, including `solo`. Check the trader follows
    turns, slopes and running from both the host and a joining client. Inspect
    both blanket sides for a continuous design. Capture one after trader death,
    recall and send it out again to confirm its size and cargo persist.
11. Use `/eld summon saddled donphan` and check its empty inventory in Creative.
    In Survival, check that neither the wheel nor mounted right-click opens
    cargo and that removing a legacy saddle recovers its contents. Verify
    re-equipping fails without consuming the saddle. Check both spellings.

### Adding a mount

Add a `CaravanMount` entry with its first riding seat, model bone, trader
coordinates and lift. Add a matching spawn profile and blanket resolver with
its fitted layers. Only add a cosmetic assignment for player-equippable mounts. Supply riding data if needed. The
command reads the mount list automatically. Configure natural habitat weights
in `CaravanBiomeSelector` separately.

## Testing switch

Production value:

```java
private static final boolean ALLOW_NON_NATURAL_TRADERS_FOR_TESTING = false;
```

For a local test only, set it to true, force one custom result to weight 100 in `vanilla_wtrader_spawns.json`, summon a wandering trader, and interact with it.

Restore the constant and selection weights before release.
