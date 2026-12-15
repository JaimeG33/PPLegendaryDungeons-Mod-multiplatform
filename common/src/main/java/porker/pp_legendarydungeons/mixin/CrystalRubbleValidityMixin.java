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
        if ((Object) this != BlockEntityType.BRUSHABLE_BLOCK) return;
        for (var pile : ModBlocks.RUBBLE_PILES) {
            if (pile.block().isPresent() && state.is(pile.block().get())) {
                result.setReturnValue(true);
                return;
            }
        }
    }
}
