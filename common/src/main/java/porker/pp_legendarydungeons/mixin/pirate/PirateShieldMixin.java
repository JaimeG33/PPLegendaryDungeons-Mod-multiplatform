package porker.pp_legendarydungeons.mixin.pirate;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.entities.PillagerPirate;

@Mixin(LivingEntity.class)
abstract class PirateShieldMixin {
    // Observe the accepted block before an axe disables the shield.
    // Both loaders distinguish melee from projectiles here, even when shield durability loss is zero.
    @Inject(method = "hurt", at = @At(value = "FIELD",
            target = "Lnet/minecraft/tags/DamageTypeTags;IS_PROJECTILE:Lnet/minecraft/tags/TagKey;"))
    private void eld$blocked(DamageSource source, float amount, CallbackInfoReturnable<Boolean> callback) {
        if (source.getEntity() instanceof PillagerPirate pirate && !pirate.level().isClientSide) {
            if (source.getDirectEntity() == pirate) pirate.blocked(false);
            else if (source.getDirectEntity() instanceof AbstractArrow arrow && arrow.getOwner() == pirate)
                pirate.blocked(true);
        }
    }
}
