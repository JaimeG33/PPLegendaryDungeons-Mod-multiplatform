package porker.pp_legendarydungeons.tidal;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import porker.pp_legendarydungeons.setup.ModBlockEntities;

public final class TidalCrystal extends BlockEntity {
    private Direction direction = Direction.UP;
    private boolean pull;
    private boolean enabled = true;
    private int range = 64;
    private Current cached;
    private boolean dirty = true;

    public TidalCrystal(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TIDAL_CRYSTAL.get(), pos, state);
    }

    // Creative Ctrl + pick block reads the local block entity.
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        return saveWithoutMetadata(lookup);
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        tag.putString("Direction", direction.getName());
        tag.putString("Mode", pull ? "pull" : "push");
        tag.putInt("Range", range);
        tag.putBoolean("Enabled", enabled);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        direction = Direction.byName(tag.getString("Direction"));
        if (direction == null) direction = Direction.UP;
        pull = "pull".equals(tag.getString("Mode"));
        range = tag.contains("Range", Tag.TAG_INT) ? Mth.clamp(tag.getInt("Range"), 1, 128) : 64;
        enabled = !tag.contains("Enabled", Tag.TAG_BYTE) || tag.getBoolean("Enabled");
        dirty = true;
    }

    static void tick(Level level, BlockPos pos, BlockState state, TidalCrystal crystal) {
        if (!crystal.enabled) return;
        Direction face = TidalCrystalBlock.resolve(state, crystal.direction);
        if (crystal.dirty || (crystal.cached != null && crystal.cached.face() != face)
                || (level.getGameTime() + pos.hashCode()) % 5 == 0) {
            crystal.cached = crystal.trace(level, face);
            crystal.dirty = false;
        }
        if (crystal.cached != null) Currents.submit((ServerLevel) level, crystal.cached);
    }

    private Current trace(Level level, Direction face) {
        int limit = face.getAxis().isVertical() ? level.getHeight() : range;
        BlockPos.MutableBlockPos cursor = worldPosition.mutable();
        int length = 0;
        while (length < limit) {
            cursor.move(face);
            if (level.isOutsideBuildHeight(cursor) || !level.hasChunkAt(cursor)) break;
            BlockState water = level.getBlockState(cursor);
            if (!water.is(Blocks.WATER) || !water.getFluidState().isSource()) break;
            length++;
        }
        return length == 0 ? null : new Current(worldPosition, face, pull, length);
    }
}
