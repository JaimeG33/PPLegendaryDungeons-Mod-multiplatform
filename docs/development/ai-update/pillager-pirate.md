# Pillager Pirate playtest

Use an open, disposable Normal world on each loader. Start in Spectator and use
one fresh Pirate per trial. For the ship captain, use `/eld event place pirate_ship`
and open the cabin. Check the 1.2-scale Pirate stand, equipped axe and crossbow,
and 30 seconds of Regeneration I and Resistance I on entry and both land revivals.
The bow Evoker should remain unchanged. Older
preview Pirates retain their saved NoAI and equipment.

```mcfunction
/summon pp_legendarydungeons:pillager_pirate ~12 ~ ~
/tag @e[type=pp_legendarydungeons:pillager_pirate,sort=nearest,limit=1] add pirate_trial
/eld combat inspect @e[tag=pirate_trial,limit=1]
```

Switch to Survival with armor and a shield. Repeat the inspection command
between actions. Timers are in ticks, with 20 ticks per second.

1. Check shots from 12 blocks and axe attacks within reach. Step behind cover
   during aiming. Aim should reset and the loaded arrow should stay. Check
   the offhand pose, axe swing and both spell animations with a second observer.
2. Block a shot and an axe hit. Each should increment only its own counter,
   even when the axe disables the shield. A miss should increment neither.
3. Have a second player enter within 24 blocks behind cover. The threshold
   should fall from 30 to 27. A skeleton hitting the Pirate should add one
   enemy for 15 seconds and take priority for five. Repeat hits refresh the timer.
4. For a short solo trial, prime the counter on a fresh Pirate before combat.
   Block once, watch the first Speed II drink and retreat beyond 12 blocks.
   Expect pursuit, 90 seconds of Speed II and at least 30 seconds before reuse.

   ```mcfunction
   /data merge entity @e[tag=pirate_trial,limit=1] {eld_pirate:{MeleeBlocks:29}}
   ```

5. In Spectator, set a fresh Pirate to 9 HP, then 8 HP twice, waiting two
   seconds each time. Expect 9 HP, then 16 HP after the one-time heal, then
   8 HP with no second drink. Test burning
   and wading separately. Both protections should last eight minutes.

   ```mcfunction
   /data merge entity @e[tag=pirate_trial,limit=1] {Health:9.0f}
   /data merge entity @e[tag=pirate_trial,limit=1] {Health:8.0f}
   /data merge entity @e[tag=pirate_trial,limit=1] {Health:8.0f}
   /data merge entity @e[tag=pirate_trial,limit=1] {Fire:160s}
   /attribute @e[tag=pirate_trial,limit=1] minecraft:generic.water_movement_efficiency base set 0.6
   ```

6. Observe fang lines at range and rings up close. Keep fighting for a minute,
   then save and reload. Check healing, block counts, unlock, cooldowns and
   the three-Vex cap. Unloaded Vexes reserve slots until their expiry.
7. Check the decorative stand, vanilla Pillagers and an ordinary Evoker as
   controls. Their behavior should remain unchanged.

## Water steering and patrol home

1. Spawn a fresh Pirate on a deck in Spectator. Inspect the feet coordinates
   with `/data get entity @e[tag=pirate_trial,limit=1] eld_pirate.Home`.
   Check that a spawn over shallow water finds dry space nearby. A two-block
   ceiling should be too low for the default scaled Pirate.
2. Switch to Survival and lure it off a ledge into deep water. Move sideways,
   then reverse direction. Check the target and water flag with combat inspect.
   It should turn to pursue or stop to attack, including after drinking.
3. Switch back to Spectator. With a walkable shore and loaded home chunk,
   check that it returns and resumes short patrols. Reload and verify the post.
4. To relocate the post, substitute valid dry feet coordinates in the same
   dimension in this example. Run while idle. The Java setter validates the
   position, whereas a direct NBT edit bypasses that validation.

   ```mcfunction
   /data merge entity @e[tag=pirate_trial,limit=1] {eld_pirate:{Home:{X:100,Y:65,Z:200}}}
   ```

## Adaptive combat trials

Repeat on Fabric and NeoForge with fresh Pirates. Compare the server trace
against the actual equipment and projectiles. Use a second observer where possible.

~~~mcfunction
/eld combat debug @e[tag=pirate_trial,limit=1] on
/data get entity @e[tag=pirate_trial,limit=1] eld_pirate.Adaptive
/data get entity @e[tag=pirate_trial,limit=1] HandItems
/eld combat debug @e[tag=pirate_trial,limit=1] off
~~~

1. Maintain 19 blocks with a moving target and land at least three weak
   shots per 15 seconds. Check Fortify after three far windows and Assault
   after five very-far windows. Repeat with ten separated far windows. A
   bystander alone should trigger neither. Change targets halfway through.
2. Watch a requested upgrade replace a real cast. Fangs spends 240 ticks
   and occupies 40. Vexes spends 600 and occupies 100 without reserving a
   summon. Break sight before tick 20 and check no upgrade occurs. Save
   before and after release. Verify no duplicate effects and 0/25/50 odds.
3. Check that an existing loaded single stays single. The next fresh load
   should take ten legal ticks with Quick Charge III and fire three piercing
   arrows after twenty aim ticks. Verify single and composite tip durations
   on susceptible players. Check one rocket volley and no refill on reload.
4. Land three melee hits while staying within five blocks. Check axe upgrades
   II/I then V/II. Block the opening swing, then allow it to land. Check
   two or three thrusts only while reach holds. Enter and leave shallow water.
5. Approach from either side, including with a left-handed Pirate. Check
   counter and volley order, the stored charge, catch and folded arms.
   Rush inside five blocks during Assault with Speed II active. Try waiting
   out its 300 ticks while the Pirate casts and while its weapon returns.
6. Check direct and missed trident impacts indoors, in clear weather and
   thunderstorms. Expect one flash, 14 raw direct and 6 nearby enemy damage.
   Inspect allies, copper, rods and flammables. Unload either end during
   flight, kill the owner and check late returns for duplication.
7. Fight at 6–11 blocks after drinks for splash throws. Place allies across
   side shots and behind piercing targets. Compare damage with an ordinary
   Pillager. Verify shield credit for blocked tridents and lack of credit
   for piercing bypasses. Verify no crossbow bonus on splash or storm damage.
8. Rejoin during casts and swaps. Check both player-kill and non-player
   deaths with stowed gear. No temporary trident or special payload should
   drop. The single 2% upgraded weapon roll ignores Looting.

## 1.3 aquatic combat and empowerment trials

Repeat these trials with a fresh pirate on each loader. Keep a second client
nearby to observe the spin and fishing line. Use the combat debug command above
to compare the server phase, cast, cooldowns, home range and pull distance.

1. Keep the pirate fighting within 20 blocks. Summon ordinary Vexes beside
   its own summons. Give one Strength I and another Strength II. On EMPOWER,
   expect red particles, 30 seconds of Strength I or II, and no change to the
   capped Vex. Move one beyond 24 blocks before release. Verify Fangs pays
   the cooldown and summoning still works independently.
2. Lure a pirate from a dry post into deep water. Check the complete drink,
   dual tridents and 15-second hunt. Swim below the post, then 24 blocks
   horizontally away. Repeat with a target switch and Spectator. Retreat
   should continue through the loss of a target and Speed II.
3. Dodge a dash, block another and move an ally into the path. Check for one
   shield credit and no extra melee hit. Watch for a harmless home burst.
4. Try a reachable bank, an inaccessible deck, an ice roof and an obstructed
   home. Watch for vertical recovery after a stall or ten seconds of retreat.
   Reload during the hunt, recovery and a weapon swap. Check that normal fall
   damage resumes and no trident, charged arrow or stored weapon duplicates.
5. Stay offshore through 15 seconds of shore fire. Repeat at 3, 10 and 20
   blocks. Measure the pull from a remote client, aiming for four blocks up
   and at most eight horizontally. Check Slowness IV for four seconds.
   Break sight before latch, then block the axe opener on another trial.
   Only a landed opener should lead to the two forced thrusts.
6. After a successful personal Strength upgrade check for the eight-minute
   effect and a single hook without a bonus splash. Compare the original
   Home data across both dry captain revivals. Repeat the ordinary combat
   trials above and check both dedicated servers for client class references.
