# Functions suppress ordinary command feedback. tellraw sends the saved metadata directly.
execute unless entity @s[type=minecraft:player] run return 0
tellraw @s [{"text":"Nearby managed Pokémon records: "},{"nbt":"\"pp_legendarydungeons:DungeonPokemon\"","entity":"@e[type=cobblemon:pokemon,tag=pp_dungeon_pokemon,distance=..24,sort=nearest,limit=3]"}]
tellraw @s [{"text":"Nearest managed Pillager record: "},{"nbt":"\"pp_legendarydungeons:DungeonMob\"","entity":"@e[type=minecraft:pillager,tag=pp_dungeon_mob,distance=..24,sort=nearest,limit=1]"}]
