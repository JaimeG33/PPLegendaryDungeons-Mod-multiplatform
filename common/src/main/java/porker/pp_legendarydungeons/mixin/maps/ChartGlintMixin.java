package porker.pp_legendarydungeons.mixin.maps;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.items.maps.charting.UnchartedMapItem;

/** Keep the visual local to carried items. No permanent enchantment or glint override to undo. */
@Mixin(ItemStack.class)
abstract class ChartGlintMixin {
    @Inject(method = "hasFoil", at = @At("HEAD"), cancellable = true)
    private void ppLegendaryDungeons$chartGlint(CallbackInfoReturnable<Boolean> callback) {
        ItemStack stack = (ItemStack) (Object) this;
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(UnchartedMapItem.ACTIVE)) return;
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i) == stack) {
                callback.setReturnValue(true);
                return;
            }
        }
    }
}
