package porker.pp_legendarydungeons.features.dungeon_combat;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;

import porker.pp_legendarydungeons.features.dungeon_factions.DungeonFactionService;

/** Checks the current enrollment when a task runs, including after a Brain rebuild. */
public final class EncounterBrainTask implements BehaviorControl<LivingEntity> {
    private final BehaviorControl<? super LivingEntity> task;
    private final boolean movementOnly;

    public EncounterBrainTask(BehaviorControl<? super LivingEntity> task, boolean movementOnly) {
        this.task = task;
        this.movementOnly = movementOnly;
    }

    private boolean blocked(LivingEntity entity) {
        if (!(entity instanceof PokemonEntity pokemon) || pokemon.getOwnerUUID() != null
                || pokemon.getPokemon().isPlayerOwned() || !DungeonFactionService.isEnrolled(pokemon)) return false;
        if (!movementOnly) return true;
        var combat = NativeDungeonCombat.get(pokemon);
        return combat != null && combat.ownsMovement() && !pokemon.isBattling() && !pokemon.isBusy()
                && pokemon.getBeamMode() == 0;
    }

    @Override
    public Behavior.Status getStatus() {
        return task.getStatus();
    }

    @Override
    public boolean tryStart(ServerLevel level, LivingEntity entity, long tick) {
        return !blocked(entity) && task.tryStart(level, entity, tick);
    }

    @Override
    public void tickOrStop(ServerLevel level, LivingEntity entity, long tick) {
        if (blocked(entity)) task.doStop(level, entity, tick);
        else task.tickOrStop(level, entity, tick);
    }

    @Override
    public void doStop(ServerLevel level, LivingEntity entity, long tick) {
        task.doStop(level, entity, tick);
    }

    @Override
    public String debugString() {
        return task.debugString();
    }
}
