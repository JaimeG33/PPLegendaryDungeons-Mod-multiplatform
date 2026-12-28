# Repeatable world events

[Addon events and optional example pack](WORLD_EVENT_ADDONS.md)

Development version for Fabric and NeoForge. Use a disposable world for placement and raid checks.

## Dig at a Rocky Outcrop

The structure pool references Cobblemon 1.8.4’s `cobblemon:habitats/rocky_outcrop5`. Only the ELD variant changes the single exposed azalea into a dusty coarse-dirt Dig site. Its processor keeps one habitat block and converts the other four to dripstone. The original habitat feature and Crystal Caves pools are unchanged. The new variant uses a separate random-spread structure set with 18-chunk spacing and 8-chunk separation in plains, meadows, windswept hills, windswept gravelly hills, savannas and stony peaks.

In a new area of a test world, try the following commands. Placing a structure can overwrite terrain. For a quick interaction check, use just the last command over a flat surface.

```mcfunction
/place structure pp_legendarydungeons:dig_outcrop
/eld event list ~ ~ ~
/setblock ~3 ~ ~ pp_legendarydungeons:dig_site
```

1. Bring your own healthy idle Pokémon within four blocks of the dust with Dig equipped. Keep a clear sightline and stay near your Pokémon. Walk-in and send-out use a one-second check. No battle move is needed.
2. Expect one roll for raw iron, emerald, common geode or rare geode with weights 45, 30, 20 and 5. A separate 5% bonus roll uses `pp_legendarydungeons:maps/random/find_random_dungeon`. That table calls `prepare_map` and the dungeon branch creates an uncharted item. Keep that path when editing the pool.
3. Stay nearby, reload and rejoin. Check that rewards do not repeat. Advance five days, leave the radius for at least a second, then re-enter. Check a Pokémon without Dig, a busy Pokémon and two players arriving together.
4. To check the map deterministically, override the bonus chance to 1 in a test datapack, run `/reload`, then use `/eld event trigger X Y Z` on the site. Check the uncharted map and its existing charting workflow. Restore the normal chance afterward.

## Caravans

Craft a post with three oak planks across the top, lead, emerald and bell across the middle, and an oak fence in the bottom center. For an operator test, place it on open ground.

```mcfunction
/give @s pp_legendarydungeons:caravan_post
/eld event inspect X Y Z
/eld event trigger X Y Z
```

Replace X Y Z with the block coordinates. Look 32–48 blocks out for the group. A successful trigger reports the spawn coordinates. Test both the post and an existing vanilla village. The village destination comes from the loaded start piece at dawn. No building is added. The village check runs first. Stops within 128 blocks of an attempt share that roll and any subsequent cooldown. A blocked attempt consumes the dawn.

* Check a mounted trader, two llamas and one to four custom followers, with at most one map-bearing follower. Compare with an ordinary `/eld summon caravan`, which keeps the single rider and llamas. Use `/eld summon caravan group` in a separate clearing for a full event visit 5–11 blocks away without a post. This respects the active group limit and shares the regional cooldown.
* Check movement toward the destination, trading, obstructed approaches and a restart. Kill the lead separately and make sure the wild mount is still available after the group leaves.
* Use `/time add 1d` to cross each dawn. Arrival has a 10% chance with a player within 96 blocks. Departure is two dawns later. A day 20 arrival leaving on day 22 with six skipped dawns next rolls on day 29. A backward clock change cannot replay dawns. Jumping forward skips intermediate rolls.
* Temporarily set chance to 1 in the test pack for repeatable dawn checks. Verify that visiting later on a missed day does not roll.

## Operator pirate prototype

**Use an empty ocean in a disposable world.** The three possible footprints extend east, west and south. Later arrivals and restoration clear ordinary blocks, including player builds, inside a reserved 9 × 9 × 16 volume. An extra row above is checked for clearance. Preview prints the slot coordinates and draws private end-rod outlines for ten seconds with an action-bar notification. After initialization it only shows reserved slots. Filled or unopened loot chests, unknown block entities, unbreakable blocks and players block placement.

Place the controller in the first air block above deep open water, normally Y 63. Leave at least three full layers of water below the planned ships. Clear kelp and other obstructions. Use a difficulty above Peaceful.

```mcfunction
/setblock ~ 63 ~ pp_legendarydungeons:world_event_controller
/eld event preview ~ 63 ~
/eld event trigger ~ 63 ~
/eld event inspect ~ 63 ~
```

Keep the same X and Z or substitute absolute coordinates. The first trigger reserves the east slot and at least one extra slot. It saves a sanitized palette from the vanilla upright back half. The fixture currently requires a 9 × 9 × 16 template and uses fixed north-facing slots.

1. Confirm three armed pillagers. Unload their chunks and restart before killing the last one. Only deaths of registered members count.
2. Check the local defeat message and retained wreck. After 5–10 skipped dawns, each eligible dawn rolls 25%. Run `/eld event trigger X Y Z` again at the original controller after each crew is defeated to bypass the wait and check rotation between extra slots. The command reports the selected slot and crew count.
3. Alter the original wreck after defeating the crew. Use `/eld event restore X Y Z confirm` to rebuild blocks without the crew or original inventory. Test a filled chest and a blocked slot separately.
4. Inspect suspended encounters before using `/eld event reset X Y Z confirm`. Reset forgets missing crew, including unloaded survivors. Account for them first. It cannot undo block changes.

## Authoring

Place JSON under `data/<namespace>/world_events/` and use `/reload`. An operator can set a controller’s `Definition` string with `/data merge block X Y Z {Definition:"example:my_event"}`. Saved state is scoped by dimension, definition and position. Removing a definition pauses new activations. Use a new ID for incompatible changes.

The bundled definitions demonstrate `move`, `caravan` and `raid`. Caravan and raid use dedicated lifecycle handlers. Generic `daily`, `move` and `defeat` definitions accept a positive cooldown in days and a loot ID or ordered actions. Probability defaults to 1. Moon is optional, with values 0–7. A defeat target is a Minecraft entity type or Cobblemon species ID. Defeat callbacks require a world entity.

```json
{
  "trigger": "defeat",
  "target": "minecraft:pillager",
  "radius": 16,
  "cooldown": 2,
  "actions": [
    {"type": "loot", "id": "pp_legendarydungeons:world_events/dig_outcrop", "y": 1},
    {"type": "message", "id": "event.pp_legendarydungeons.defeated"}
  ]
}
```

Action offsets use world axes. A `pokemon` action uses a spawn profile ID. A `mob` action uses a supported dungeon mob ID and a `behavior` combat profile. An `excavate` action must stand alone and point to an existing configured move controller. The controller owns its delayed excavation and spent state. The repeatable outcrop leaves its terrain intact.

Operator commands require permission level 2. List searches nearby loaded physical anchors. Inspect reports stored state, preview reports radius and raid bounds, and trigger bypasses ordinary timing. A forced trigger can grant loot again. Avoid repeated resets or forced placement on live servers.

## NeoForge development startup

If the launch fails with `PokemonEntity overrides final method` and the trace includes
`TransformerClassWriter.getCommonSuperClass` and `Frame.merge`, Architectury is
resolving class types before NeoForge applies Cobblemon's access transformers.
The named method can change from `getDimensions` to `canBreatheUnderwater` when
only the first access rule is copied. Check the code that triggers class loading
before adding access rules.

In the original mixed encounter loop, javac reused one local slot for the native
entity, an effect and the `PokemonEntity` pattern variable. Keep the typed lookup
inside `EventGroups.memberId`. It returns the persistent Pokémon UUID for Cobblemon
and the entity UUID for ordinary mobs. Registration, damage credit and defeat
tracking must use the same ID. See also `PokemonChest.cargoDropSource`.

The fishing and staged-encounter death callback can trigger the same failure.
The compiled callback reused local slot 3 for a UUID, a Pokémon pattern variable
and a server player. Architectury's frame calculation then tried to load
`PokemonEntity` while merging those types. Keep fishing defeat lookup in
`DefeatEvents.creditFishingDefeat`. The delayed defeat loop also delegates
Pokémon faint checks and species lookup to small helpers, keeping Pokémon
pattern variables out of its reused loop locals. Cobblemon already supplies
the NeoForge access rule that removes `final` from `LivingEntity.getDimensions`.
This failure occurs before that rule is applied.

For manual verification, start the NeoForge development client and confirm it
reaches the title screen. In a disposable world with the example pack, activate
`eld_example:ancient_guardians`. Defeat one member, save and reload, then defeat
the other. Check `/eld event progress X Y Z` for one completion and no active
encounter. Repeat with the defeat order reversed after the cooldown.
Also confirm a staged pirate member death is credited and a reserved fishing
Pokémon's defeat releases its reservation without counting as a capture.
