# B — Crystal geodes

Branch `codex/crystal-b`, based on `2fe62b2`. No context compaction observed. Static inspection only. No builds, automated tests or game sessions.

## Interface for A and F

Assign the existing archaeology table to the brushable site. All tables below use the prefix `pp_legendarydungeons:dungeons/crystal_caves/`. Each dig table rolls exactly one item even with Luck. Leave claim handling to the excavation system. No geode ownership or dropped-item scanner is involved.

| Archaeology | Portable item under pp_legendarydungeons | Main reward |
| --- | --- | --- |
| dig_standard_rubble | common_geode | standard_rubble_pile1 |
| dig_standard_rubble2 | rare_geode | standard_rubble_pile2 |
| dig_secret_rubble | secret_geode | secret_rubble_pile |
| dig_royal_rubble | royal_geode | royal_rubble_pile |

The opener supplies Luck and location at use time. Every opening also rolls broken_rubble_pile1 once, including its 1-in-100 Ancient Key pool. Secret retains its separate key chance. Both now reference key_dungeon_base. Keep legacy destruction functions inactive to prevent duplicate salvage. Existing legacy fragment stacks have no conversion here.

Merge ModGeodes.register() before ModCreativeTabs.register(), retain the four creative entries and all translations from both branches. No structure or worldgen changes.

## Manual checks for the maintainer

- On each loader in Survival, run `/give @s pp_legendarydungeons:common_geode 3` and repeat with the three other IDs. Use in either hand. Verify one consumed per opening, half-second cooldown per tier, particles, sound and tier rewards. Creative preserves the stack.
- Fill inventory, then open the last geode and a stack of two. Check the vacated slot and overflow at your feet. Confirm another player can use a traded geode.
- Try `/loot give @s loot pp_legendarydungeons:dungeons/crystal_caves/dig_secret_rubble` and each actual brushable tier with Luck. Verify a single geode, with the multi-item roll only after opening. Check that recovered keys open current secret vaults.
- Verify per-player excavation separately during F. The item does not determine who picks it up after brushing.
