package porker.pp_legendarydungeons.tidal;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.*;
import porker.pp_legendarydungeons.setup.ModBlockEntities;

public final class TidalCrystalBlock extends BaseEntityBlock {
    private static final MapCodec<TidalCrystalBlock> CODEC = simpleCodec(TidalCrystalBlock::new);
    private static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final BooleanProperty MIRRORED = BooleanProperty.create("mirrored");

    public TidalCrystalBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(MIRRORED, false));
    }

    @Override protected MapCodec<TidalCrystalBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, MIRRORED);
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return mirror == Mirror.NONE ? state : state.setValue(FACING, mirror.mirror(state.getValue(FACING))).cycle(MIRRORED);
    }

    static Direction resolve(BlockState state, Direction local) {
        Direction front = state.getValue(FACING);
        Direction right = state.getValue(MIRRORED) ? front.getCounterClockWise() : front.getClockWise();
        return switch (local) {
            case NORTH -> front;
            case SOUTH -> front.getOpposite();
            case EAST -> right;
            case WEST -> right.getOpposite();
            default -> local;
        };
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TidalCrystal(pos, state);
    }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.TIDAL_CRYSTAL.get(), TidalCrystal::tick);
    }
}
