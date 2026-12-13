package porker.pp_legendarydungeons.mixin.dungeon_combat;

import com.cobblemon.mod.common.api.ai.BehaviourConfigurationContext;
import com.cobblemon.mod.common.api.ai.config.task.AttackAngryAtTaskConfig;
import com.cobblemon.mod.common.api.ai.config.task.GetAngryAtAttackerTaskConfig;
import com.cobblemon.mod.common.api.ai.config.task.HateEntityTaskConfig;
import com.cobblemon.mod.common.api.ai.config.task.MeleeAttackTaskConfig;
import com.cobblemon.mod.common.api.ai.config.task.SwitchToPanicWhenHurtTaskConfig;
import com.cobblemon.mod.common.api.ai.config.task.SwitchToPanicWhenHostilesNearbyTaskConfig;
import com.cobblemon.mod.common.api.ai.config.task.TargetEntityTaskConfig;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.features.dungeon_combat.EncounterBrainTask;

@Mixin(value = {AttackAngryAtTaskConfig.class, GetAngryAtAttackerTaskConfig.class,
        HateEntityTaskConfig.class, MeleeAttackTaskConfig.class, SwitchToPanicWhenHurtTaskConfig.class,
        SwitchToPanicWhenHostilesNearbyTaskConfig.class, TargetEntityTaskConfig.class}, remap = false)
abstract class CobblemonCombatTasksMixin {
    @Inject(method = "createTask", at = @At("RETURN"), cancellable = true)
    private void ppLegendaryDungeons$guardCombatTask(LivingEntity entity, BehaviourConfigurationContext context,
            CallbackInfoReturnable<BehaviorControl<LivingEntity>> callback) {
        if (entity instanceof PokemonEntity && callback.getReturnValue() != null) {
            callback.setReturnValue(new EncounterBrainTask(callback.getReturnValue(), false));
        }
    }
}
