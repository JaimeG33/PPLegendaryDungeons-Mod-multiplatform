package porker.pp_legendarydungeons.mixin.lootr;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.compat.lootr.RubbleAppearance;

/**
 * Lootr's brushable calls both vanilla super methods while syncing. Send only
 * the decorative flag, leaving Lootr in charge of private player rewards.
 */
@Mixin(BlockEntity.class)
public abstract class RubbleSyncMixin {
    @Inject(method = "getUpdateTag", at = @At("RETURN"))
    private void ppLegendaryDungeons$sendRubble(HolderLookup.Provider registries,
                                                CallbackInfoReturnable<CompoundTag> result) {
        if (this instanceof RubbleAppearance appearance && appearance.ppLegendaryDungeons$isRubbleTable()) {
            result.getReturnValue().putBoolean(RubbleAppearance.UPDATE_KEY, true);
        }
    }

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void ppLegendaryDungeons$readRubble(CompoundTag tag, HolderLookup.Provider registries,
                                               CallbackInfo callback) {
        if (this instanceof RubbleAppearance appearance) {
            appearance.ppLegendaryDungeons$showRubble(tag.getBoolean(RubbleAppearance.UPDATE_KEY));
        }
    }
}
