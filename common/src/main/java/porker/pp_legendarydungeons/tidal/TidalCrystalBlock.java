package porker.pp_legendarydungeons.tidal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.*;
import porker.pp_legendarydungeons.setup.ModBlockEntities;

public final class TidalCrystalBlock extends BaseEntityBlock {
    private static final MapCodec<TidalCrystalBlock> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(TidalCrystalBlock.<TidalCrystalBlock>propertiesCodec(), Codec.BOOL.optionalFieldOf("inverted", false)
                    .forGetter((TidalCrystalBlock block) -> block.inverted)).apply(instance, TidalCrystalBlock::new));
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    private static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    // The template frame is independent of the player's initial aim.
    private static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final BooleanProperty MIRRORED = BooleanProperty.create("mirrored");
    private final boolean inverted;

    public TidalCrystalBlock(Properties properties, boolean inverted) {
        super(properties);
        this.inverted = inverted;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(MIRRORED, false)
                .setValue(POWERED, false).setValue(ACTIVE, !inverted));
    }

    @Override protected MapCodec<TidalCrystalBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, MIRRORED, POWERED, ACTIVE);
    }

    BlockState withPower(BlockState state, boolean powered, boolean enabled) {
        return state.setValue(POWERED, powered).setValue(ACTIVE, enabled && powered == inverted);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return withPower(defaultBlockState(), context.getLevel().hasNeighborSignal(context.getClickedPos()), true);
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof TidalCrystal crystal)) return;
        CustomData data = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        if (placer != null && (data == null || !data.contains("Direction"))) {
            // Same six-way aim as a dispenser. Explicit builder NBT takes priority.
            crystal.aim(Direction.orderedByNearest(placer)[0].getOpposite());
        }
        crystal.refreshPower();
    }

    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor,
                                              BlockPos neighborPos, boolean moving) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof TidalCrystal crystal) {
            crystal.refreshPower();
        }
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
