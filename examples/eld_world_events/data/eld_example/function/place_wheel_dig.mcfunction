# Anchor at the block two blocks east of the executor. Avoid duplicate markers.
execute align xyz positioned ~2.5 ~ ~0.5 unless entity @e[type=minecraft:interaction,tag=eld_example_dig,distance=..0.1] run summon minecraft:interaction ~ ~ ~ {width:1.0f,height:1.0f,response:1b,Tags:["eld_event=eld_example:wheel_dig","eld_example_dig"]}
