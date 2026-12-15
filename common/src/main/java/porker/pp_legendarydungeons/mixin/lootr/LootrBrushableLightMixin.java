package porker.pp_legendarydungeons.mixin.lootr;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import porker.pp_legendarydungeons.blocks.CrystalRubbleBlock;

/** Keep light in the shared block state, independent of Lootr's per-player appearance. */
@Pseudo
@Mixin(targets = "noobanidus.mods.lootr.common.block.LootrBrushableBlock", remap = false)
public abstract class LootrBrushableLightMixin extends BrushableBlock {
    protected LootrBrushableLightMixin(Block result, SoundEvent brush, SoundEvent complete, Properties properties) {
        super(result, brush, complete, properties);
    }

    // Lootr overrides this vanilla method. Its published Fabric name is intermediary.
    @Inject(method = {"createBlockStateDefinition", "method_9515"}, at = @At("TAIL"), require = 0)
    private void ppLegendaryDungeons$addRubble(StateDefinition.Builder<Block, BlockState> builder, CallbackInfo ci) {
        builder.add(CrystalRubbleBlock.RUBBLE);
        // BlockState caches emission immediately after the state definition is built.
        properties().lightLevel(state -> state.hasProperty(CrystalRubbleBlock.RUBBLE)
                && state.getValue(CrystalRubbleBlock.RUBBLE) ? CrystalRubbleBlock.LIGHT : 0);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void ppLegendaryDungeons$ordinaryByDefault(CallbackInfo ci) {
        if (defaultBlockState().hasProperty(CrystalRubbleBlock.RUBBLE)) {
            registerDefaultState(defaultBlockState().setValue(CrystalRubbleBlock.RUBBLE, false));
        }
    }
}
