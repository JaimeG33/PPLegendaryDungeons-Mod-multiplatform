package porker.pp_legendarydungeons.features.dungeon_combat;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.UUID;

/** A transient launch snapshot. The projectile's entity tag survives save/load as a stale marker. */
public interface EncounterProjectile {
    String ORIGIN_TAG = "pp_eld_encounter_projectile";

    Origin ppLegendaryDungeons$getEncounterOrigin();

    void ppLegendaryDungeons$setEncounterOrigin(Origin origin);

    record Origin(ResourceKey<Level> dimension, UUID shooter, CombatAssignment assignment,
                  String instance, ResourceLocation faction, UUID intended, long expiresAt) {}
}
