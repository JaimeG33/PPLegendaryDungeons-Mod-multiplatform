package porker.pp_legendarydungeons.mixin.trades;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import porker.pp_legendarydungeons.client.CaravanSaddleWheel;

@Mixin(Minecraft.class)
abstract class RiddenSaddleUseMixin {
    @Shadow private int rightClickDelay;

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void ppLegendaryDungeons$useRiddenSaddle(CallbackInfo callback) {
        if (CaravanSaddleWheel.useRiddenSaddle((Minecraft) (Object) this)) {
            rightClickDelay = 4;
            callback.cancel();
        }
    }
}
