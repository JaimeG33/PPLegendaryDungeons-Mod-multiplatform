package porker.pp_legendarydungeons.mixin.pirate;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.items.PillagerPirateStandItem;
import porker.pp_sas.client.model.StandModels;
import porker.pp_sas.item.StandPreset;

@Mixin(value = StandModels.class, remap = false)
abstract class PirateStandItemMixin {
    // SAS normally only considers stacks of minecraft:armor_stand for its miniature renderer.
    @Inject(method = "preset", at = @At("HEAD"), cancellable = true)
    private static void ppLegendaryDungeons$piratePreset(ItemStack stack, CallbackInfoReturnable<StandPreset> callback) {
        if (stack.getItem() instanceof PillagerPirateStandItem) callback.setReturnValue(StandPreset.HEADED);
    }
}
