# Legendary Dungeons addon examples

Use a disposable Minecraft 1.21.1 world with Cobblemon 1.8.4 and the updated Legendary Dungeons mod. Put this folder or the packaged ZIP in the world datapacks directory and run `/reload`. Use a separate open location for each controller.

The pack adds automatic desert caravan selection to eligible visits. Everything else starts at a block or interaction entity controller. The two pirate examples can replace ordinary blocks automatically. Only use them in empty test areas.

## Quick start

Stand on flat ground, and run the following commands.

```mcfunction
/function eld_example:place_howl_shrine
/eld event validate ~2 ~ ~
/eld event preview ~2 ~ ~
```

The function places a chiseled tuff controller in air. For a fresh test world use `/time set 18000` for full moon night. Open the sent-out Pokemon's usual Shift + left-click wheel after half a second. Look for **Use Move: Howl** with the Normal icon. Listen for the wolf and check the particles at the shrine and nearby players. Both activation methods share the eight-day cooldown. Advance another full lunar cycle with `/time add 192000` to test the other method.

Try a single sprite on all six faces before moving.

```mcfunction
/data merge block ~2 ~ ~ {DisplayTexture:"minecraft:block/amethyst_block"}
/data remove block ~2 ~ ~ DisplayTexture
```

In Survival, mine a spare controller and check that it takes time to break and drops nothing, including with Silk Touch.

## Invisible wheel-only Dig

Move to a separate empty spot on flat ground. Stay still during setup.

```mcfunction
/function eld_example:place_wheel_dig
/eld event validate ~2 ~ ~
/eld event preview ~2 ~ ~
```

Send out a healthy Pokemon with Dig equipped within six blocks. Proximity and right-click should give no loot. Open the Pokemon wheel and choose **Use Move: Dig** with the Ground icon. Expect dirt particles, a breaking sound, loot and green particles around the user. The option returns after 30 seconds per player. Check another Pokemon without Dig and try a restart. To remove the nearest example marker within six blocks use the following command.

```mcfunction
/kill @e[type=minecraft:interaction,tag=eld_example_dig,sort=nearest,limit=1,distance=..6]
```

## Other controllers

Substitute the definition name in this command.

```mcfunction
/setblock ~2 ~ ~ pp_legendarydungeons:world_event_controller{Definition:"eld_example:ancient_cache",DisplayBlock:"minecraft:coarse_dirt"}
```
Replace relative coordinates with the actual controller position after moving.

| Definition under eld_example | How to try it |
|---|---|
| howl_shrine | On a full-moon night, send out a healthy Pokémon with Howl equipped within six blocks. Right-click the controller empty-handed or select Howl on the wheel. Expect a message and one day of increased local wolf odds. |
| ancient_cache | Create the scoreboard objective below, then approach with Dig equipped. Leave and increase your score. Return for five seconds, then enter again. A second player should have separate progress. |
| expedition | Right-click on open dry ground. Look 32 to 48 blocks away for a desert merchant group with a Copperajah. The active caravan limit still applies. |
| ancient_guardians | Right-click on level ground with space three blocks east and west. In Survival expect a hostile Golurk and iron golem. Test friendly fire, idle assistance and staying engaged with their own targets. |
| returning_pirates | In open ocean, place at Y 63 with clear water east, west and south. The first visit places the ship. Defeat all three pirates, wait six dawns and return. |
| built_in_ship | Use the same setup but place the upright vanilla back half at controller offset (12,-3,-8) before placing the controller. The event saves those blocks and adds crew. |
| restoring_ruins | On empty land, preview then trigger manually. Alter a plank and use restore. The example uses a wreck as a ruined building. |

```mcfunction
/scoreboard objectives add boss_defeats dummy
/scoreboard players add @s boss_defeats 1
```

Use the second command only after first opening the cache. A production boss reward function can increment this score once for each contributor.

## Diagnostics

```mcfunction
/eld event list ~ ~ ~
/eld event influences ~ ~ ~
/eld event debug_spawn ~ ~ ~
/eld event progress X Y Z
/eld event trigger X Y Z
/eld event restore X Y Z confirm
```

The Howl diagnostic samples up to twelve distinct species and bucket combinations over thirty seconds. Allow natural spawn attempts. It shows base and adjusted weights, not guaranteed percentages. The effect expires after 24,000 server ticks even if the area unloads.

For a repeatability check, save during an encounter, restart, and return. Check that existing participants are still tracked. Do not use forced completion while living members remain unless you deliberately want to leave them in the world.
