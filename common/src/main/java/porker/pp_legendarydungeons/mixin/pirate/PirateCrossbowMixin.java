package porker.pp_legendarydungeons.mixin.pirate;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.CrossbowItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import porker.pp_legendarydungeons.entities.PillagerPirate;

@Mixin(CrossbowItem.class)
abstract class PirateCrossbowMixin {
    // Mark each shot separately, including rockets and every Multishot projectile.
    @Inject(method = "shootProjectile", at = @At("HEAD"))
    private void eld$markShot(LivingEntity shooter, Projectile projectile, int index, float speed,
                              float spread, float angle, LivingEntity target, CallbackInfo callback) {
        if (shooter instanceof PillagerPirate) projectile.addTag(PillagerPirate.SHOT_TAG);
    }
}
