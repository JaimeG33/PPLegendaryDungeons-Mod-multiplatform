# ELD → Freedom Frontiers integration handoff

## Purpose and status

ELD 1.3.0 adds server APIs for the settlement caravan, personal Dig marker,
research fishing and pirate encounter features requested by Freedom Frontiers
(FF). Target Minecraft 1.21.1 and Cobblemon 1.8.4, with shared code for Fabric
and NeoForge. FF owns quest acceptance, rewards, settlement data, dialogue,
ransom and failure handling. ELD has no dependency on FF, Mebahel's RPG
Quests or Questlog.

These changes are in source. NeoForge startup and gameplay verification remain
pending. A fix for an early Architectury class-loading failure is included.
Do not pin a release artifact until the maintainer has built and verified it.

## API access

Import `porker.pp_legendarydungeons.world_events.WorldEvents` and the interfaces
in `porker.pp_legendarydungeons.api.worldevents`. Obtain services using
`WorldEvents.caravans()`, `moveMarkers()`, `fishing()`, `structures()` and
`encounters()`. Call operations on the server thread. Close returned
subscriptions when FF stops. Use `WorldEventTypes.Location` for a dimension
key and immutable block position.

Use caller-owned UUIDs for requests, markers, fishing sessions and encounters.
Use a stable resource ID for a shared ship. Persist these IDs in FF and query
ELD after restart. ELD marks saved data dirty before notifying listeners.
Normal Minecraft world saving determines when it reaches disk. Callbacks are
live notifications and are not replayed on restart. FF should deduplicate
rewards using its own saved state.

## Settlement caravans

Register a `CaravanApi.DestinationProvider` with
`WorldEvents.caravans().registerProvider(providerId, provider)`. Its
`nearby(level, playerPosition, radius)` supplies eligible destinations and
`chance(level, destination, baseChance)` supplies a probability from 0 to 1.
Providers run in resource ID order; invalid probabilities are ignored.
Return the supplied chance for destinations FF does not manage. This preserves
the configured chance for standalone posts.

Use `new CaravanApi.Destination(id, location, villageStart, villageBounds)`.
For a claimed generated village, supply the same start position and bounds
that ELD discovers so the bell and village share a roll. For a player-built
settlement, leave the village fields null. FF should compute the requested
2% ordinary village chance and the 5% + tier + Businessman bonus for claimed
settlements. The cumulative Businessman bonuses are 0, 2, 5, 10 and 20
percentage points.

```java
var caravans = WorldEvents.caravans();
var subscription = caravans.onResult(result -> {
    if (result.status() == CaravanApi.Status.SPAWNED) {
        // Record arrival against result.id() in FF.
    }
});
var result = caravans.request(level,
        new CaravanApi.Request(questInstanceId, destination, null));
// A null profile selects the automatic biome path.
var saved = caravans.result(level, questInstanceId);
```

`inspect(level, destination)` reports the effective chance when available
and current blocking reason without rolling. `cancel(level, requestId)` retires
pending work. Requests retain their IDs and results across saves and are
retried through existing processing. A successful or cancelled ID cannot
be reused for a new visit. A nearby player and loaded terrain are required.
Legacy datapack requests retain their original expiry.

## Personal move markers

```java
var markers = WorldEvents.moveMarkers();
var marker = new MoveMarkerApi.Marker(markerId, playerId,
        ResourceLocation.parse("eld_example:personal_dig"),
        new WorldEventTypes.Location(level.dimension(), grassPos));
markers.create(level, marker);
var subscription = markers.onActivation(activation -> {
    // Match instance and player, then grant the quest item once.
});
// On abandonment or completion
markers.remove(level, markerId);
```

The example event uses `move` with `activation: "wheel"`, radius 6 and
player scope. It invokes `eld_example:personal_dig` as the triggering player.
Activation reports the instance, player UUID, Pokémon UUID, move and location.
Ownership is checked when offering and accepting the move. Personal particles
are sent to the owner. Removing an unloaded marker records a tombstone for
cleanup on load. Use a fresh UUID for each replacement at the same position.
Ordinary unowned sites keep coordinate-based progress.

## Research fishing

```java
var fishing = WorldEvents.fishing();
var session = fishing.activate(level, new FishingInfluenceApi.Activation(
        fishingId, playerId, ResourceLocation.parse("eld_example:magikarp_variants"),
        new WorldEventTypes.Location(level.dimension(), researchBoatPos)));
var subscription = fishing.onCapture(capture -> {
    // Match capture.instance() and capture.player(), then save FF credit.
    // Capture includes Pokémon UUID, species, pattern, shiny, IVs,
    // ordinal and remaining allowance.
});
// Query fishing.inspect(level, fishingId) or revoke(level, fishingId).
```

The example profile lives at
`data/eld_example/fishing_influences/magikarp_variants.json`.
It specifies radius 32, priority 100, ten captures, a 75% target roll,
nonstandard Magikarp Jump patterns, 1/30 shiny odds and IV minimum 20
with 10% perfect odds per stat. The target roll uses the bobber position.
The current implementation selects alternatives by base weight across
available buckets and falls back to the native target if no alternative is
available. Verify mixed-pool rates and pattern application in gameplay.

Datapack actions `start_fishing_influence` and `stop_fishing_influence`
take the profile ID as `id` and use the triggering player. Java activation
supports a remote origin. Use a fresh UUID for a new allowance. A failed throw
does not consume a capture. Revocation and battle escape release the
reservation and restore original post-bait traits when the entity is loaded.
Unloaded restoration is deferred. Only confirmed captures increment the count.

## Permanent ships and staged pirates

```java
var ships = WorldEvents.structures();
var result = ships.placeOnce(level, new StructureApi.Request(
        shipKey, ResourceLocation.parse("minecraft:shipwreck/with_mast"),
        researchOrigin, researchBounds, 32, 64, Rotation.NONE, 0));
var encounters = WorldEvents.encounters();
var state = encounters.prepare(level, new EncounterApi.Request(
        encounterId, shipKey, ResourceLocation.parse("eld_example:ship_captain"),
        ResourceLocation.parse("eld_example:ship_crew")));
var subscription = encounters.onDefeat(defeat -> {
    // defeat.instance(), defeat.member(), defeat.complete()
});
// Poll encounters.inspect(level, encounterId) until CAPTAIN_READY.
// Call activateCombat(level, encounterId) or dismiss(level, encounterId).
```

Use one ship key per research structure and dimension across all players.
Placement searches loaded water, checks clearance and bounds, and records the
ship before enrolling crew. Blocked searches are queued for retry.
`find(level, shipKey)` returns the saved placement and deck anchors.
Subsequent calls preserve player edits. An interrupted placement stays
blocked for manual inspection. The second fixture is
`minecraft:shipwreck/rightsideup_full`.

Encounter requests queue per ship. The captain is protected while awaiting
the decision. Combat activation adds the crew and enables the same captain.
The example group contains two pillagers and two vindicators, with
Quick Charge III and Multishot I on separate crossbows. Saved membership
tracks UUIDs, and unloaded members do not count as defeats. Use `cancel`
to retire a session or `recover` to retire an abandoned one. Cleanup retries
for unloaded members. Check the returned stage and reason before proceeding.

## Examples and manual verification

The repository includes the installable `examples/eld_world_events` pack.
It contains `eld_example:personal_dig`, `eld_example:magikarp_variants`,
`eld_example:ship_captain` and `eld_example:ship_crew`. See
`docs/development/WORLD_EVENT_ADDONS.md` for additional examples.

Before release, verify both loaders with standalone ELD and with FF. Check
one natural roll for a claimed village with two players, duplicate and queued
caravan requests across restart, two owners at a Dig site, PC captures and the
tenth fishing capture, escape and revocation, obstructed water, modified ships,
partial crew creation and peaceful dismissal. Confirm all five combat UUIDs
and final defeat notification.

## Release and known limits

Target version is 1.3.0. The expected NeoForge filename is
`cobblemon-eld-1.3.0-neoforge-mc1.21.1-cob1.8.4.jar`.
The release commit and SHA-512 are pending. No verified 1.3.0 artifact is
available in this handoff.

The NeoForge development startup fix isolates Pokémon lookups in the death
callback to avoid Architectury resolving Cobblemon classes before its access
transformers run. Confirm the client reaches the title screen after rebuilding.
Compilation, startup and gameplay have not been verified for this handoff.
Interrupted ship placement has no automatic regeneration path. Encounter
recovery retires the session. Fishing rate and multiplayer lifecycle behavior
still require the manual checks above.
