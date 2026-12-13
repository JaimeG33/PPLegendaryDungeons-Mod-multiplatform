package porker.pp_legendarydungeons.mixin.dungeon_combat;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import porker.pp_legendarydungeons.features.dungeon_combat.EncounterDamage;

@Mixin(LivingEntity.class)
abstract class EncounterHealthLossMixin {
    /**
     * Both 1.21.1 loaders use this health write after damage reductions and absorption.
     * Local variables belong to this invocation even if a callback causes nested damage.
     */
    @Redirect(method = "actuallyHurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;setHealth(F)V"))
    private void ppLegendaryDungeons$observeHealthLoss(LivingEntity victim, float health,
                                                      DamageSource source, float amount) {
        EncounterDamage.Outcome outcome = EncounterDamage.beforeHealthWrite(victim, source);
        victim.setHealth(health);
        if (outcome != null) {
            EncounterDamage.afterHealthWrite(outcome, victim.getHealth());
        }
    }
}
