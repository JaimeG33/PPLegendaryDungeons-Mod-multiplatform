package porker.pp_legendarydungeons.mixin.trades;

import com.cobblemon.mod.common.api.riding.RidingStyle;
import com.cobblemon.mod.common.api.riding.behaviour.RidingController;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.features.wtraders.CopperajahTrader;

@Mixin(value = RidingController.class, remap = false)
abstract class TraderRideStyleMixin {
    // A trader is a passenger with no player driver. On a step down Cobblemon can
    // request AIR, clear the land-only controller and eject the entire passenger list.
    @Inject(method = "checkForNewTransition", at = @At("HEAD"), cancellable = true)
    private void ppLegendaryDungeons$traderOnLand(LivingEntity driver, CallbackInfoReturnable<RidingStyle> result) {
        if (driver != null) return;
        var controller = (RidingController) (Object) this;
        if (CopperajahTrader.seatedTrader(controller.getEntity()) != null
                && controller.getBehaviours().containsKey(RidingStyle.LAND)) {
            result.setReturnValue(RidingStyle.LAND);
        }
    }
}
