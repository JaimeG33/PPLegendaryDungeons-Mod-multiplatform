package porker.pp_legendarydungeons.tidal;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import porker.pp_legendarydungeons.environment.EnvironmentalInput;
import porker.pp_legendarydungeons.setup.ModBlockEntities;

public final class TidalCrystal extends BlockEntity implements EnvironmentalInput {
    private final TidalOutlets outlets = new TidalOutlets();
    private final List<Current> paths = new ArrayList<>();
    private boolean enabled = true;
    private boolean environmentalInput;
    // Apply incoming NBT once, then let the blockstate (including debug stick edits) own collision.
    private Boolean pendingPassThrough;
    private BlockState tracedState;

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
        outlets.save(tag);
        tag.putBoolean("Enabled", enabled);
        tag.putBoolean(TidalCrystalBlock.PASS_THROUGH_KEY,
                pendingPassThrough != null && (level == null || !level.isClientSide)
                        ? pendingPassThrough : getBlockState().getValue(TidalCrystalBlock.PASS_THROUGH));
        tag.putBoolean(NBT_KEY, environmentalInput);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        outlets.load(tag);
        enabled = !tag.contains("Enabled", Tag.TAG_BYTE) || tag.getBoolean("Enabled");
        pendingPassThrough = tag.contains(TidalCrystalBlock.PASS_THROUGH_KEY, Tag.TAG_BYTE)
                ? tag.getBoolean(TidalCrystalBlock.PASS_THROUGH_KEY) : null;
        environmentalInput = tag.getBoolean(NBT_KEY);
        // Defer world access until after chunk or structure placement has finished.
        tracedState = null;
    }

    void aim(Direction direction) {
        outlets.select(direction);
        tracedState = null;
        syncSettings();
    }

    @Override public boolean getEnvironmentalInput() {
        return environmentalInput;
    }

    @Override public void setEnvironmentalInput(boolean powered) {
        if (environmentalInput == powered || !(level instanceof ServerLevel)) return;
        environmentalInput = powered;
        refreshPower();
        syncSettings();
    }

    private void syncSettings() {
        setChanged();
        if (level instanceof ServerLevel server) {
            BlockState state = getBlockState();
            server.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    void refreshPower() {
        if (!(level instanceof ServerLevel server)) return;
        BlockState state = getBlockState();
        TidalCrystalBlock block = (TidalCrystalBlock) state.getBlock();
        boolean powered = environmentalInput || server.hasNeighborSignal(worldPosition);
        BlockState updated = block.withPower(state, powered, enabled);
        if (pendingPassThrough != null) {
            updated = updated.setValue(TidalCrystalBlock.PASS_THROUGH, pendingPassThrough);
            pendingPassThrough = null;
        }
        if (state != updated) {
            tracedState = null;
            server.setBlock(worldPosition, updated, Block.UPDATE_CLIENTS);
        }
    }

    static void tick(Level level, BlockPos pos, BlockState state, TidalCrystal crystal) {
        if (state != crystal.tracedState) {
            crystal.refreshPower();
            state = crystal.getBlockState();
        }
        if (!state.getValue(TidalCrystalBlock.ACTIVE)) {
            crystal.paths.clear();
            crystal.tracedState = state;
            return;
        }
        if (state != crystal.tracedState || (level.getGameTime() + pos.hashCode()) % 5 == 0) {
            crystal.paths.clear();
            for (Direction local : crystal.outlets.directions) {
                Direction face = TidalCrystalBlock.resolve(state, local);
                Current path = crystal.trace(level, face, crystal.outlets.range(local), crystal.outlets.pull(local));
                if (path != null) crystal.paths.add(path);
            }
            crystal.tracedState = state;
        }
        for (Current path : crystal.paths) Currents.submit((ServerLevel) level, path);
    }

    private Current trace(Level level, Direction face, int range, boolean pull) {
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
