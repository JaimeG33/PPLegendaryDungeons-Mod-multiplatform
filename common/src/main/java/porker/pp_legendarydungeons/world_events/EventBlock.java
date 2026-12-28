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

    @Override protected RenderShape getRenderShape(BlockState state) {
        return state.is(ModBlocks.EVENT.get()) ? RenderShape.INVISIBLE : super.getRenderShape(state);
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

    public static final class Anchor extends BlockEntity implements EventSite {
        private String display = "";
        private BlockState model;
        private net.minecraft.resources.ResourceLocation texture;

        public net.minecraft.resources.ResourceLocation displayTexture() { return texture; }

        public BlockState displayState() {
            if (model==null) {
                model=Blocks.STRUCTURE_BLOCK.defaultBlockState();
                if (!display.isBlank() && level!=null) {
                    try {
                        var parsed=net.minecraft.commands.arguments.blocks.BlockStateParser.parseForBlock(
                                level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK),
                                display,false).blockState();
                        if (!parsed.is(ModBlocks.EVENT.get()) && !parsed.isAir()) model=parsed;
                    } catch (com.mojang.brigadier.exceptions.CommandSyntaxException ignored) {
                        // The saved block may belong to a mod that is no longer installed.
                    }
                }
            }
            return model;
        }

        @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
            var tag=new CompoundTag();
            tag.putString("DisplayBlock",display);
            if (texture!=null) tag.putString("DisplayTexture",texture.toString());
            return tag;
        }

        @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
            return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
        }

        private String definition = "pp_legendarydungeons:pirate_test";

        public Anchor(BlockPos pos, BlockState state) {
            super(ModBlockEntities.EVENT.get(), pos, state);
        }

        public String id() {
            if (getBlockState().is(ModBlocks.POST.get())) return "pp_legendarydungeons:caravan";
            if (getBlockState().is(ModBlocks.DIG_SITE.get())) return "pp_legendarydungeons:dig_outcrop";
            return definition;
        }

        @Override public boolean onlyOpCanSetNbt() { return true; }

        @Override public void setLevel(Level level) {
            super.setLevel(level);
            if (level instanceof ServerLevel server) server.getServer().execute(() -> {
                if (!isRemoved() && WorldEvents.loaded.add(this)) NearbySites.changed(server);
            });
        }

        @Override public void clearRemoved() {
            super.clearRemoved();
            if (level instanceof ServerLevel server) server.getServer().execute(() -> {
                if (!isRemoved() && WorldEvents.loaded.add(this)) NearbySites.changed(server);
            });
        }

        @Override public void setRemoved() {
            super.setRemoved();
            if (level instanceof ServerLevel server)
                server.getServer().execute(() -> { WorldEvents.loaded.remove(this); NearbySites.changed(server); });
        }

        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.putString("Definition", definition);
            if (texture!=null) tag.putString("DisplayTexture",texture.toString());
            if (!display.isEmpty()) tag.putString("DisplayBlock",display);
        }

        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            display=tag.getString("DisplayBlock");
            texture=tag.contains("DisplayTexture") ? net.minecraft.resources.ResourceLocation.tryParse(tag.getString("DisplayTexture")) : null;
            model=null;
            if (tag.contains("Definition")) definition = tag.getString("Definition");
            if (level instanceof ServerLevel server) NearbySites.changed(server);
        }
    }
}
