package porker.pp_legendarydungeons.mixin.lootr;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.blocks.CrystalRubbleBlock;
import porker.pp_legendarydungeons.compat.lootr.RubbleAppearance;
import porker.pp_legendarydungeons.setup.ModBlocks;

/**
 * New conversions sync the marker in the block state. Legacy Lootr gravel only
 * retained its archaeology table, so use that for the first update and relight.
 */
@Mixin(BlockEntity.class)
public abstract class RubbleSyncMixin {
    @Inject(method = "getUpdateTag", at = @At("RETURN"))
    private void ppLegendaryDungeons$sendRubble(HolderLookup.Provider registries,
                                                CallbackInfoReturnable<CompoundTag> result) {
        if (this instanceof RubbleAppearance appearance) {
            BlockEntity entity = (BlockEntity) (Object) this;
            var state = entity.getBlockState();
            var marker = CrystalRubbleBlock.RUBBLE;
            if (state.hasProperty(marker) && state.getValue(marker)) return;
            String id = appearance.ppLegendaryDungeons$rubbleId();
            if (id.isEmpty()) return;
            result.getReturnValue().putString(RubbleAppearance.UPDATE_KEY, id);

            // Avoid mutating the chunk during packet construction or loading it again.
            if (state.hasProperty(marker) && entity.getLevel() instanceof ServerLevel level) {
                var server = level.getServer();
                var pos = entity.getBlockPos();
                server.tell(new TickTask(server.getTickCount(), () -> {
                    if (!entity.isRemoved() && level.hasChunkAt(pos) && level.getBlockEntity(pos) == entity
                            && level.getBlockState(pos) == state && !appearance.ppLegendaryDungeons$rubbleId().isEmpty()) {
                        level.setBlock(pos, state.setValue(marker, true), Block.UPDATE_CLIENTS);
                    }
                }));
            }
        }
    }

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void ppLegendaryDungeons$readRubble(CompoundTag tag, HolderLookup.Provider registries,
                                               CallbackInfo callback) {
        if (this instanceof RubbleAppearance appearance) {
            if (!tag.contains(RubbleAppearance.UPDATE_KEY)) {
                appearance.ppLegendaryDungeons$setRubblePile(null);
                return;
            }
            String id = tag.getString(RubbleAppearance.UPDATE_KEY);
            appearance.ppLegendaryDungeons$setRubblePile(ModBlocks.RUBBLE_PILES.stream()
                    .filter(pile -> pile.id().equals(id)).findFirst().orElse(null));
        }
    }
}
