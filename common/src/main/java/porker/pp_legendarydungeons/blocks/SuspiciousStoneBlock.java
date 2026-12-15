package porker.pp_legendarydungeons.blocks;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;
import java.util.Locale;

/**
 * A solid obstacle authored with vanilla block_state item components.
 * The event channel is local to a controller's bounds, never a global ID.
 */
public final class SuspiciousStoneBlock extends Block {
    private static final MapCodec<SuspiciousStoneBlock> CODEC = simpleCodec(SuspiciousStoneBlock::new);
    public static final EnumProperty<Appearance> APPEARANCE = EnumProperty.create("appearance", Appearance.class);
    public static final IntegerProperty EVENT = IntegerProperty.create("event", 1, 8);
    public static final IntegerProperty GROUP = IntegerProperty.create("group", 1, 8);
    public static final EnumProperty<Result> RESULT = EnumProperty.create("result", Result.class);

    public enum Appearance implements StringRepresentable {
        DEEPSLATE(Blocks.DEEPSLATE),
        COBBLED_DEEPSLATE(Blocks.COBBLED_DEEPSLATE),
        SMOOTH_BASALT(Blocks.SMOOTH_BASALT),
        COBBLESTONE(Blocks.COBBLESTONE),
        STONE(Blocks.STONE),
        ANDESITE(Blocks.ANDESITE),
        TUFF(Blocks.TUFF),
        GRAVEL(Blocks.GRAVEL);

        private final Block block;

        Appearance(Block block) {
            this.block = block;
        }

        public Block block() {
            return block;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public enum Result implements StringRepresentable {
        AIR, GRAVEL, BURST, KEEP;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    @FunctionalInterface
    public interface Interaction {
        void use(ServerPlayer player, BlockPos pos, BlockState state);
    }

    private static Interaction interaction;

    public static void onUse(Interaction handler) {
        interaction = handler;
    }

    public SuspiciousStoneBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(APPEARANCE, Appearance.DEEPSLATE)
                .setValue(EVENT, 1)
                .setValue(GROUP, 1)
                .setValue(RESULT, Result.AIR));
    }

    @Override
    protected MapCodec<SuspiciousStoneBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(APPEARANCE, EVENT, GROUP, RESULT);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (interaction == null || !player.getMainHandItem().isEmpty() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            interaction.use(serverPlayer, pos.immutable(), state);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        ItemStack stack = new ItemStack(this);
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY
                .with(APPEARANCE, state)
                .with(EVENT, state)
                .with(GROUP, state)
                .with(RESULT, state));
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines,
                                TooltipFlag flag) {
        BlockState state = stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY)
                .apply(defaultBlockState());
        lines.add(Component.translatable("block.pp_legendarydungeons.suspicious_stone.preset",
                state.getValue(APPEARANCE).block().getName(), state.getValue(EVENT),
                state.getValue(GROUP), state.getValue(RESULT).getSerializedName()));
    }
}
