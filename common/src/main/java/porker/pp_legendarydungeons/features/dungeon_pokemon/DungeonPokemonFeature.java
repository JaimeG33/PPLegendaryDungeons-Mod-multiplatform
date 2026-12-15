package porker.pp_legendarydungeons.features.dungeon_pokemon;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.features.FeatureContext;
import porker.pp_legendarydungeons.server.PerformanceDiagnostics;
import porker.pp_legendarydungeons.features.dungeon_combat.DungeonCombatCommands;
import porker.pp_legendarydungeons.features.dungeon_combat.DungeonCombatSpawns;

public final class DungeonPokemonFeature {
    public static final String DUNGEON_POKEMON_MARKER_TAG = "pp_dungeon_pokemon";
    private static final String MOB_MARKER_TAG = "pp_dungeon_mob";
    private static final String ROLE_PREFIX = "pp_behavior=";
    private static final String WARNED_TAG = "pp_eld_combat_marker_warned";
    private static final double MARKER_DISTANCE = 80.0;

    private DungeonPokemonFeature() {}

    public static void check(FeatureContext context) {
        ArmorStand anchor = context.featureMarker();
        long start = PerformanceDiagnostics.start();
        var markers = context.level().getEntitiesOfClass(ArmorStand.class,
                anchor.getBoundingBox().inflate(MARKER_DISTANCE),
                marker -> marker.isAlive() && isCombatMarker(marker)
                        && marker.distanceToSqr(anchor) <= MARKER_DISTANCE * MARKER_DISTANCE);

        PerformanceDiagnostics.secondaryScan(start);
        for (ArmorStand marker : markers) {
            if (!context.processedCombatMarkers().add(marker.getUUID())) {
                continue;
            }
            try {
                if (spawn(context, marker) == null) {
                    warn(marker, "Entity insertion or registration failed");
                } else {
                    marker.discard();
                }
            } catch (RuntimeException exception) {
                warn(marker, exception.getMessage());
            }
        }
    }

    private static Entity spawn(FeatureContext context, ArmorStand marker) {
        boolean pokemon = marker.getTags().contains(DUNGEON_POKEMON_MARKER_TAG);
        if (pokemon && marker.getTags().contains(MOB_MARKER_TAG)) {
            throw new IllegalArgumentException("Conflicting Pokémon and mob marker tags");
        }
        if (marker.getCustomName() == null) {
            throw new IllegalArgumentException("Marker needs a CustomName");
        }
        ResourceLocation id = ResourceLocation.parse(marker.getCustomName().getString().trim());
        ResourceLocation behavior = null;
        for (String tag : marker.getTags()) {
            if (tag.startsWith(ROLE_PREFIX)) {
                if (behavior != null || tag.length() == ROLE_PREFIX.length()) {
                    throw new IllegalArgumentException("Marker needs exactly one nonempty behavior tag");
                }
                behavior = DungeonCombatCommands.modId(tag.substring(ROLE_PREFIX.length()));
            }
        }
        if (!pokemon && behavior == null) {
            throw new IllegalArgumentException("Mob marker needs a behavior tag");
        }
        var level = context.level();
        var enrollment = behavior == null ? null
                : DungeonCombatSpawns.enrollment(level, marker.blockPosition(), behavior, "", true, pokemon);
        return pokemon
                ? DungeonPokemonSpawner.spawn(level, marker.position(), marker.getYRot(), marker.getXRot(),
                        null, id, enrollment)
                : DungeonCombatSpawns.spawnMob(level, marker.position(), marker.getYRot(), marker.getXRot(),
                        id, enrollment);
    }

    private static boolean isCombatMarker(ArmorStand marker) {
        return marker.getTags().contains(DUNGEON_POKEMON_MARKER_TAG) || marker.getTags().contains(MOB_MARKER_TAG);
    }

    private static void warn(ArmorStand marker, String reason) {
        if (marker.addTag(WARNED_TAG)) {
            LegendaryDungeons.LOGGER.warn("[Dungeon Combat] Marker {} at {}: {}",
                    marker.getUUID(), marker.blockPosition(), reason);
        }
    }
}
