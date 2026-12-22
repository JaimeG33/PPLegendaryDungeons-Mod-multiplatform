package porker.pp_legendarydungeons.mixin.trades;

import com.cobblemon.mod.common.client.entity.PokemonClientDelegate;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.WanderingTrader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.features.wtraders.CaravanMount;

/** Keep the native seat assignment and player positions. Only the trader needs a centered locator. */
@Mixin(value = PokemonClientDelegate.class, remap = false)
abstract class TraderSeatLocatorMixin {
    @Inject(method = "getSeatLocator", at = @At("RETURN"), cancellable = true)
    private void pp$traderLocator(Entity passenger, CallbackInfoReturnable<String> result) {
        if (!(passenger instanceof WanderingTrader) || !(passenger.getVehicle() instanceof PokemonEntity mount)) return;
        var type = CaravanMount.of(mount);
        if (type == null || !type.seat.equals(result.getReturnValue())) return;
        var delegate = (PokemonClientDelegate) (Object) this;
        if (delegate.getLocatorStates().containsKey(type.traderLocator)) result.setReturnValue(type.traderLocator);
    }
}
