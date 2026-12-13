package porker.pp_legendarydungeons.mixin.dungeon_combat;

import com.cobblemon.mod.common.api.ai.BehaviourConfigurationContext;
import com.cobblemon.mod.common.api.ai.config.task.FollowWalkTargetTaskConfig;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.features.dungeon_combat.EncounterBrainTask;

@Mixin(value = FollowWalkTargetTaskConfig.class, remap = false)
abstract class CobblemonWalkTaskMixin {
    @Inject(method = "createTask", at = @At("RETURN"), cancellable = true)
    private void ppLegendaryDungeons$guardWalkTask(LivingEntity entity, BehaviourConfigurationContext context,
            CallbackInfoReturnable<BehaviorControl<LivingEntity>> callback) {
        if (entity instanceof PokemonEntity && callback.getReturnValue() != null) {
            callback.setReturnValue(new EncounterBrainTask(callback.getReturnValue(), true));
        }
    }
}
