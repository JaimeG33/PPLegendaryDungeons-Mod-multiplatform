# E — Dig completion

Started with the master context and C and D handoffs. No context compaction observed. No builds, automated tests, game launch or structure and worldgen changes.

The common Dig callback stages the controller's validated snapshot before applying neighboring physics. If a write fails, it attempts to roll back staged positions that still contain its replacement. This cannot undo external mod callbacks. The spent controller remains in the floor. Dust, sounds and a nearby actionbar message signal completion. Extra particle bursts are capped at 32 stones per event.

## Manual setup for Fabric and NeoForge

In a spare area, place the controller flush with the floor, clear above it. Use the four stacks from [C](C.md) for a wall next to it. Use this preset to include groups 1–4.

```mcfunction
/give @s pp_legendarydungeons:move_controller[minecraft:block_entity_data={id:"pp_legendarydungeons:move_controller",Event:1,Groups:15,Radius:6,Duration:30}]
/give @s pp_legendarydungeons:loose_rubble
```

1. Paint a continuous two-block-high path with air and burst. Use gravel at the edges and keep for supported lining. Keep with a gravel appearance becomes ordinary falling gravel. Place some unrelated obsidian and event 2 stones nearby.
2. Follow [D](D.md) to activate. Check the clear path, burst debris, ordinary lining, intact unrelated blocks and stable loose rubble. No wall loot should appear. Only loose rubble gets a dungeon breaking exception. Check with a shovel under active dungeon rules.
3. Check a second player cannot repeat Dig after reloading. Replace the controller and wall to try the other trigger. Change one target mid-countdown and expect the event to cancel before any transformation.

Only the marked outcomes define clearance. The handler never widens a path into neighboring terrain. Loose rubble has no drops or gravity and uses a gravel model.
