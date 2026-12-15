package porker.pp_legendarydungeons.mixin.lootr;

import net.minecraft.core.HolderLookup;
import porker.pp_legendarydungeons.setup.ModBlocks;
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
 * the decorative variant, leaving Lootr in charge of private player rewards.
 */
@Mixin(BlockEntity.class)
public abstract class RubbleSyncMixin {
    @Inject(method = "getUpdateTag", at = @At("RETURN"))
    private void ppLegendaryDungeons$sendRubble(HolderLookup.Provider registries,
                                                CallbackInfoReturnable<CompoundTag> result) {
        if (this instanceof RubbleAppearance appearance) {
            String id = appearance.ppLegendaryDungeons$rubbleId();
            if (!id.isEmpty()) result.getReturnValue().putString(RubbleAppearance.UPDATE_KEY, id);
        }
    }

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void ppLegendaryDungeons$readRubble(CompoundTag tag, HolderLookup.Provider registries,
                                               CallbackInfo callback) {
        if (this instanceof RubbleAppearance appearance) {
            String id = tag.getString(RubbleAppearance.UPDATE_KEY);
            appearance.ppLegendaryDungeons$setRubblePile(ModBlocks.RUBBLE_PILES.stream()
                    .filter(pile -> pile.id().equals(id)).findFirst().orElse(null));
        }
    }
}
