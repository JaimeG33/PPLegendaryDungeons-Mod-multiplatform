package porker.pp_legendarydungeons.mixin.trades;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.features.wtraders.CaravanMount;
import porker.pp_legendarydungeons.features.wtraders.CaravanTrader;
import porker.pp_legendarydungeons.items.CaravanSaddleItem;

@Mixin(PokemonEntity.class)
abstract class CaravanPokemonMixin {
    // The wheel validates the held item before opening. Check again when the player submits
    // the action, before Cobblemon consumes or returns anything. Empty-hand removal still works.
    @Inject(method = "offerItem", at = @At("HEAD"), cancellable = true, remap = false)
    private void pp$blockDonphanSaddle(Player player, ItemStack stack, boolean cosmetic,
                                        CallbackInfoReturnable<Boolean> result) {
        if (cosmetic && stack.is(CaravanSaddleItem.SADDLE.get())
                && CaravanMount.of((PokemonEntity) (Object) this) == CaravanMount.DONPHAN) {
            result.setReturnValue(false);
        }
    }

    // Mamoswine has two spare seats. Reserve the mount until the assigned trader is released.
    @Inject(method = "canAddPassenger", at = @At("HEAD"), cancellable = true)
    private void pp$reserveCaravan(Entity passenger, CallbackInfoReturnable<Boolean> result) {
        if (CaravanTrader.reservedForOther((PokemonEntity) (Object) this, passenger)) result.setReturnValue(false);
    }
}
