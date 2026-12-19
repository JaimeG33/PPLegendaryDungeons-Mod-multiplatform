package porker.pp_legendarydungeons.mixin.trades;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.TraderLlama;
import net.minecraft.world.entity.projectile.LlamaSpit;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.features.wtraders.DefendCaravanMountGoal;

@Mixin(Projectile.class)
abstract class CaravanSpitMixin {
    // Exclude allies from the raycast so the spit still reaches a player behind them.
    @Inject(method = "canHitEntity", at = @At("HEAD"), cancellable = true)
    private void ppLegendaryDungeons$skipCaravan(Entity candidate, CallbackInfoReturnable<Boolean> result) {
        if ((Object) this instanceof LlamaSpit spit && spit.getOwner() instanceof TraderLlama llama
                && DefendCaravanMountGoal.isProtected(llama, candidate)) result.setReturnValue(false);
    }
}
