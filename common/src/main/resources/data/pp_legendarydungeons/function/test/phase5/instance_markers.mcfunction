# Run as an operator standing inside an active test zone. +11 X should also be inside the zone.
execute unless entity @s[type=minecraft:player] run return 0
summon minecraft:armor_stand ~0 ~ ~0 {Invisible:1b,Marker:1b,NoGravity:1b,Tags:["pp_feature","pp_dungeon_pokemon","pp_behavior=pp_legendarydungeons:test/phase5_active_pirate"],CustomName:'{"text":"pp_legendarydungeons:example/common/ariados"}'}
summon minecraft:armor_stand ~11 ~ ~0 {Invisible:1b,Marker:1b,NoGravity:1b,Tags:["pp_feature","pp_dungeon_pokemon","pp_behavior=pp_legendarydungeons:test/phase5_active_defender"],CustomName:'{"text":"pp_legendarydungeons:example/common/gastly"}'}
summon minecraft:armor_stand ~0 ~ ~3 {Invisible:1b,Marker:1b,NoGravity:1b,Tags:["pp_feature","pp_dungeon_mob","pp_behavior=pp_legendarydungeons:pirate"],CustomName:'{"text":"minecraft:pillager"}'}
tellraw @s {"text":"Placed three Phase 5 role markers. Wait for the feature scan, then inspect them with function pp_legendarydungeons:test/phase5/inspect_markers."}
