package porker.pp_legendarydungeons.features.dungeon_combat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;

import porker.pp_legendarydungeons.features.dungeon_mobs.DungeonMobManager;
import porker.pp_legendarydungeons.features.dungeon_pokemon.DungeonPokemonManager;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;

record CombatActor(CombatAssignment assignment, BlockPos home, String instance) {
    static CombatActor of(LivingEntity entity) {
        if (entity instanceof PokemonEntity) {
            var record = DungeonPokemonManager.getRecord(entity.getUUID()).orElse(null);
            return record == null || record.combat() == null ? null
                    : new CombatActor(record.combat(), record.homePosition(), record.instanceId());
        }
        var record = DungeonMobManager.getRecord(entity.getUUID()).orElse(null);
        return record == null || record.data().combat() == null ? null
                : new CombatActor(record.data().combat(), record.data().homePosition(), record.data().instanceId());
    }

    boolean sharesEncounter(CombatActor other) {
        if (!instance.isEmpty() || !other.instance.isEmpty()) {
            return !instance.isEmpty() && instance.equals(other.instance);
        }
        if (!assignment.group().isEmpty() || !other.assignment.group().isEmpty()) {
            return !assignment.group().isEmpty() && assignment.group().equals(other.assignment.group());
        }
        return assignment.isolatedId() != null && assignment.isolatedId().equals(other.assignment.isolatedId());
    }
}
