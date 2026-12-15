package porker.pp_legendarydungeons.moves;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

public final class MoveControllerBlock extends BaseEntityBlock {
    public static final BooleanProperty SPENT = BooleanProperty.create("spent");
    private static final MapCodec<MoveControllerBlock> CODEC = simpleCodec(MoveControllerBlock::new);

    static final BooleanProperty DIRECTIONAL = BooleanProperty.create("directional");
    // Facing alone cannot distinguish left from right in an asymmetric mirrored room.
    static final BooleanProperty MIRRORED = BooleanProperty.create("mirrored");
    static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public MoveControllerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(SPENT, false)
                .setValue(DIRECTIONAL, false).setValue(FACING, Direction.NORTH).setValue(MIRRORED, false));
    }

    @Override
    protected MapCodec<MoveControllerBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SPENT, DIRECTIONAL, FACING, MIRRORED);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) return state;
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING))).cycle(MIRRORED);
    }

    // The first row above a directional controller may itself be a solid wall.
    static BlockPos marker(BlockPos pos, BlockState state) {
        return state.getValue(DIRECTIONAL)
                ? pos.above().relative(state.getValue(FACING).getOpposite()) : pos.above();
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MoveController(pos, state);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(SPENT)) return;
        BlockPos hint = marker(pos, state);
        for (int i = 0; i < 4; i++) {
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.GRAVEL.defaultBlockState()),
                    hint.getX() + random.nextDouble(), hint.getY() + 0.1, hint.getZ() + random.nextDouble(),
                    0, 0.1, 0);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof MoveController controller) {
            EnvironmentalMoves.finish(level, controller);
        }
    }
}
