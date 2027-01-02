package porker.pp_legendarydungeons.mixin.pirate;

import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.items.PillagerPirateStandItem;
import porker.pp_legendarydungeons.setup.PillagerPirates;

@Mixin(ArmorStand.class)
abstract class PirateStandPickMixin {
    @Inject(method = "getPickResult", at = @At("HEAD"), cancellable = true)
    private void ppLegendaryDungeons$pickPirate(CallbackInfoReturnable<ItemStack> callback) {
        if (PillagerPirateStandItem.matches((ArmorStand) (Object) this)) {
            callback.setReturnValue(PillagerPirates.STAND.get().getDefaultInstance());
        }
    }
}
