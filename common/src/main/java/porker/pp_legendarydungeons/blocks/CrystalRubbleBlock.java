package porker.pp_legendarydungeons.blocks;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import porker.pp_legendarydungeons.setup.ModBlocks;

/** Lootr copies matching properties from the source block to its gravel on conversion. */
public final class CrystalRubbleBlock extends BrushableBlock {
    public static final BooleanProperty RUBBLE = BooleanProperty.create("pp_crystal_rubble");
    public static final int LIGHT = 8;

    public CrystalRubbleBlock() {
        super(Blocks.GRAVEL, SoundEvents.BRUSH_GRAVEL, SoundEvents.BRUSH_GRAVEL_COMPLETED,
                Properties.ofFullCopy(Blocks.SUSPICIOUS_GRAVEL).lightLevel(state -> LIGHT)
                        .noOcclusion().noLootTable());
        registerDefaultState(defaultBlockState().setValue(RUBBLE, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(RUBBLE);
    }

    // Resolve after registration, when vanilla completes a shared excavation.
    @Override
    public Block getTurnsInto() {
        return ModBlocks.DEPLETED_RUBBLE.get();
    }
}
