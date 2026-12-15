package porker.pp_legendarydungeons.mixin;

import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.setup.ModBlocks;

/**
 * Vanilla BrushableBlock constructs a BRUSHABLE_BLOCK entity and its renderer
 * uses the same type. Allow this additional host when chunks load or update.
 */
@Mixin(BlockEntityType.class)
public abstract class CrystalRubbleValidityMixin {
    @Inject(method = "isValid", at = @At("HEAD"), cancellable = true)
    private void ppLegendaryDungeons$acceptCrystalRubble(
            BlockState state, CallbackInfoReturnable<Boolean> result
    ) {
        if ((Object) this == BlockEntityType.BRUSHABLE_BLOCK
                && ModBlocks.CRYSTAL_RUBBLE_PILE.isPresent()
                && state.is(ModBlocks.CRYSTAL_RUBBLE_PILE.get())) {
            result.setReturnValue(true);
        }
    }
}
