package porker.pp_legendarydungeons.mixin.trades;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.features.wtraders.CopperajahTrader;

@Mixin(BodyRotationControl.class)
abstract class TraderBodyRotationMixin {
    @Shadow @Final private Mob mob;

    // Vanilla normally prevents a stationary mount from turning toward its
    // own look target when the first passenger is another mob.
    @Inject(method = "notCarryingMobPassengers", at = @At("HEAD"), cancellable = true)
    private void ppLegendaryDungeons$allowTurning(CallbackInfoReturnable<Boolean> result) {
        if (mob instanceof PokemonEntity mount && CopperajahTrader.seatedTrader(mount) != null) {
            result.setReturnValue(true);
        }
    }
}
