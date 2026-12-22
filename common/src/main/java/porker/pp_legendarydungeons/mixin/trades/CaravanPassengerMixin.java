package porker.pp_legendarydungeons.mixin.trades;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.features.wtraders.CaravanTrader;

@Mixin(PokemonEntity.class)
abstract class CaravanPassengerMixin {
    // Mamoswine has two spare seats. Reserve the mount until the assigned trader is released.
    @Inject(method = "canAddPassenger", at = @At("HEAD"), cancellable = true)
    private void pp$reserveCaravan(Entity passenger, CallbackInfoReturnable<Boolean> result) {
        if (CaravanTrader.reservedForOther((PokemonEntity) (Object) this, passenger)) result.setReturnValue(false);
    }
}
