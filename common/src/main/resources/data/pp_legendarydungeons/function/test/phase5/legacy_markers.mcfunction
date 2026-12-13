# Run in a disposable world. These actors use their real legacy spawn paths and aren't /eld test fixtures.
execute unless entity @s[type=minecraft:player] run return 0
summon minecraft:armor_stand ~2 ~ ~2 {Invisible:1b,Marker:1b,NoGravity:1b,Tags:["pp_feature","pp_dungeon_pokemon"],CustomName:'{"text":"pp_legendarydungeons:example/advanced/team_status_ceruledge"}'}
summon minecraft:armor_stand ~7 ~ ~2 {Invisible:1b,Marker:1b,NoGravity:1b,Tags:["pp_feature","scs_dungeon_enemy"],CustomName:'{"text":"bogged_sentry"}'}
summon minecraft:armor_stand ~11 ~ ~2 {Invisible:1b,Marker:1b,NoGravity:1b,Tags:["pp_feature","pp_wtraders"],CustomName:'{"text":""}'}
summon minecraft:pillager ~5 ~ ~-3 {PersistenceRequired:1b,HandItems:[{id:"minecraft:crossbow",count:1},{}],"pp_legendarydungeons:DungeonMob":{Faction:"pp_legendarydungeons:pirate_raiders",PlayerRelation:"hostile"}}
tellraw @s {"text":"Placed legacy Pokemon, sentry and trader markers plus a legacy NBT Pillager. Wait for the scan. Inspect with function pp_legendarydungeons:test/phase5/inspect_markers."}
