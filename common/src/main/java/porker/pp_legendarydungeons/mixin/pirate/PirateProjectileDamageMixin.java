package porker.pp_legendarydungeons.mixin.pirate;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import porker.pp_legendarydungeons.entities.PillagerPirate;
import porker.pp_legendarydungeons.entities.PirateTuning;

@Mixin(LivingEntity.class)
abstract class PirateProjectileDamageMixin {
    // Apply once to the impact before shields and armor. Arrow baseDamage scales with velocity.
    @ModifyVariable(method = "hurt", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float eld$boostShot(float amount, DamageSource source, float original) {
        if (amount > 0 && source.getDirectEntity() instanceof Projectile shot
                && shot.getTags().contains(PillagerPirate.SHOT_TAG)) {
            return amount + PirateTuning.PROJECTILE_BONUS;
        }
        return amount;
    }
}
