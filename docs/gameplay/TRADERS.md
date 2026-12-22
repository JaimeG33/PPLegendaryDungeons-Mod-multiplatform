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

## Copperajah traders

Use either command on open, dry ground with permission level 2. Both summon
the same saddled Copperajah and mounted WTrader. Both accept optional
coordinates at the end, bypass the biome and mount chance checks, use the
normal WTrader offer roll and leave vanilla's tracked trader UUID alone.

| Command | Companions |
|---|---|
| `/eld summon caravan` | Two trader llamas leashed directly to Copperajah |
| `/eld summon caravan solo` | No llamas or leads. No extra space needed for companions |

Natural traders have an independent 10% mount roll in plains, sunflower plains,
savanna, savanna plateau and windswept savanna. Override the biome tag
`#pp_legendarydungeons:copperajah_trader` to change the list. A failed clearance
check leaves the original trader and any llamas on foot. A successful mount
transfers only that trader's existing llama leads to Copperajah. The llamas
defend both the mount and the rider, and follow the rider's despawn timer. Ordinary
summons and structure markers keep their existing behavior.

- Use an empty hand on the mount to trade from ground level.
- The assigned mount cannot be caught or challenged. Trader death releases
  it as a wild Pokémon with its chest and detaches the llamas. If Copperajah
  dies first, its llamas follow the surviving trader. Trader expiration removes
  the mount without loot.
- The trader locks the 27 cargo slots while mounted. After the trader dies,
  use an empty hand on the unoccupied wild Copperajah to open the inventory.
  A wild defeat drops all remaining cargo and has a 15% chance to drop
  the saddle. Capture preserves the equipped saddle and all remaining cargo.
- The spawn profile is `pp_legendarydungeons:wtrader/copperajah`. The trader
  saddle rolls `pp_legendarydungeons:caravans/copperajah_trader` once at spawn.

### Poké Caravan Saddle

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

1. Put the saddle in Copperajah's cosmetic item slot. The interaction wheel
   shows a chest icon only while the saddle is equipped.
2. Choose **Access Inventory** on the wheel. While riding, look down at
   Copperajah and right-click with an empty main hand. Only the owner can
   open an owned Pokémon's saddle. Recall and fainting preserve the cargo.
3. Remove or replace the saddle in the cosmetic slot. Cobblemon returns the
   saddle and the cargo drops at Copperajah's feet. Riding works without a saddle.
   On first load or send-out, old saddles move into the slot. If another cosmetic
   occupies it, the old saddle and cargo drop beside Copperajah.

### Manual checks on Fabric and NeoForge

1. Compare fresh `/eld summon caravan solo ~5 ~ ~` and `/eld summon caravan ~-5 ~ ~`
   summons. Check the rider while idle, walking down a block and trading.
   Verify both leads end at Copperajah on the default variant. If the rider
   flickers, check the server log for `[Copperajah Trader] Server remount`
   to distinguish server recovery attempts from a possible rendering issue.
2. Save and reload. Confirm that offers, rider and chest survive. Kill the
   trader and confirm that the mount can battle and be caught. On separate
   summons check defeat, capture and killing the mount while the trader lives.
3. Craft and dye a saddle. Check that mixed carpets fail. Check the wheel before
   and after equipping through the cosmetic slot. Fill all slots, recall, send out,
   faint and revive. Check the blanket and contents. Ride in first and third
   person and have another player try the locked chest. Dismount and try
   swapping colors and removing the saddle. Check each cargo drop and icon.
4. Try a low ceiling. The command should fail cleanly. On a fresh summon,
   set the trader's `DespawnDelay` to 40 ticks and verify silent cleanup.
5. Check natural trader spawns inside and outside the biome tag. Mounted
   and walking traders should both use the same offer table.
6. In Survival, hit Copperajah and move behind it relative to the llamas.
   Check turning, pursuit and that spit crosses the mount without hurting it.
   Check ordinary trader defense and resumption of movement after trading.

## Testing switch

Production value:

```java
private static final boolean ALLOW_NON_NATURAL_TRADERS_FOR_TESTING = false;
```

For a local test only, set it to true, force one custom result to weight 100 in `vanilla_wtrader_spawns.json`, summon a wandering trader, and interact with it.

Restore the constant and selection weights before release.
