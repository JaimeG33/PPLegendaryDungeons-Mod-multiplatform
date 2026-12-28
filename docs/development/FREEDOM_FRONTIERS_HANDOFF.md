# Freedom Frontiers integration handoff

Target ELD 1.3.0, Minecraft 1.21.1 and Cobblemon 1.8.4 on Fabric and NeoForge.
The source changes are uncommitted. Record the release commit and NeoForge
JAR SHA-512 after the maintainer builds the release.

## Server API

The package is `porker.pp_legendarydungeons.api.worldevents`. Obtain services
from `WorldEvents` using `caravans()`, `moveMarkers()`, `fishing()`,
`structures()` and `encounters()`. The interfaces contain the full signatures.
Call operations on the server thread and close subscriptions when stopping.

Use stable request UUIDs for caravans, marker UUIDs for personal sites,
fishing instance UUIDs for allowances and resource IDs for shared ships.
Query saved results after restart. Callbacks are delivered after the
corresponding state is marked dirty. Minecraft saves remain subject to normal
world save timing.

Register destination providers with `CaravanApi.registerProvider`. Supply
the generated village start and bounds when associating a settlement with a
village. Use the same request ID on retries. A null profile selects the
automatic biome path. Inspect results with `result` and cancel with `cancel`.

Create personal markers with `MoveMarkerApi.create`, subscribe through
`onActivation` and remove them explicitly. Activate fishing with
`FishingInfluenceApi.activate` and listen through `onCapture`. An exhausted
instance retains its count. Revoke with `revoke`.

Place ships with `StructureApi.placeOnce`. Prepare an encounter with the ship
key, captain profile and crew group. Poll `inspect` for readiness, then call
`activateCombat` or `dismiss`. Subscribe to `onDefeat`. Use `recover` to
retire an abandoned session. Interrupted placement requires manual inspection
and remains blocked to avoid overwriting player edits.

## Examples and verification

See [world event documentation](WORLD_EVENT_ADDONS.md) and the
[example pack](../../examples/eld_world_events/README.md). The pack includes
the Magikarp profile, personal Dig event and staged crew profiles.

The maintainer should verify multiplayer ownership, duplicate requests,
restart and unload recovery, fishing distributions and PC captures, obstructed
ocean placement, modified ships and partial crew creation on both loaders.
Compilation and gameplay verification are pending.

## Release artifact

The expected NeoForge filename is
`cobblemon-eld-1.3.0-neoforge-mc1.21.1-cob1.8.4.jar`.
No 1.3.0 release artifact has been built for this handoff. Its SHA-512 is pending.
