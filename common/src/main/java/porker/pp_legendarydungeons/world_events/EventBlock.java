package porker.pp_legendarydungeons.world_events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import porker.pp_legendarydungeons.setup.ModBlockEntities;
import porker.pp_legendarydungeons.setup.ModBlocks;

public final class EventBlock extends Block implements EntityBlock {
    public EventBlock(Properties properties) {
        super(properties.pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));
    }

    @Override public void animateTick(BlockState state, Level level, BlockPos pos, net.minecraft.util.RandomSource random) {
        if (state.is(ModBlocks.DIG_SITE.get())) {
            level.addParticle(new net.minecraft.core.particles.BlockParticleOption(
                    net.minecraft.core.particles.ParticleTypes.BLOCK, Blocks.COARSE_DIRT.defaultBlockState()),
                    pos.getX()+random.nextDouble(), pos.getY()+1.08, pos.getZ()+random.nextDouble(),0,0.1,0);
        }
    }

    @Override protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof Anchor anchor) {
            if (player instanceof net.minecraft.server.level.ServerPlayer user) {
                var spec=AddonEvents.events.get(anchor.id());
                if (spec!=null) AddonEvents.evaluate(anchor,spec,user,false,false);
            }
            return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
        }
        return net.minecraft.world.InteractionResult.PASS;
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Anchor(pos, state);
    }

    public static final class Anchor extends BlockEntity {
        private String definition = "pp_legendarydungeons:pirate_test";

        public Anchor(BlockPos pos, BlockState state) {
            super(ModBlockEntities.EVENT.get(), pos, state);
        }

        String id() {
            if (getBlockState().is(ModBlocks.POST.get())) return "pp_legendarydungeons:caravan";
            if (getBlockState().is(ModBlocks.DIG_SITE.get())) return "pp_legendarydungeons:dig_outcrop";
            return definition;
        }

        @Override public boolean onlyOpCanSetNbt() { return true; }

        @Override public void setLevel(Level level) {
            super.setLevel(level);
            if (level instanceof ServerLevel server) server.getServer().execute(() -> {
                if (!isRemoved()) WorldEvents.loaded.add(this);
            });
        }

        @Override public void clearRemoved() {
            super.clearRemoved();
            if (level instanceof ServerLevel server) server.getServer().execute(() -> {
                if (!isRemoved()) WorldEvents.loaded.add(this);
            });
        }

        @Override public void setRemoved() {
            super.setRemoved();
            if (level instanceof ServerLevel server)
                server.getServer().execute(() -> WorldEvents.loaded.remove(this));
        }

        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.putString("Definition", definition);
        }

        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            if (tag.contains("Definition")) definition = tag.getString("Definition");
        }
    }
}
