package porker.pp_legendarydungeons.moves;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import porker.pp_legendarydungeons.blocks.SuspiciousStoneBlock;
import porker.pp_legendarydungeons.setup.ModBlockEntities;

import java.util.LinkedHashMap;
import java.util.Map;

public final class MoveController extends BlockEntity {
    static final int MAX_RADIUS = 6;
    private int event = 1;
    private int groups = 255;
    private int radius = MAX_RADIUS;
    private int duration = 30;
    private long due;
    private final Map<BlockPos, BlockState> pending = new LinkedHashMap<>();

    public MoveController(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MOVE_CONTROLLER.get(), pos, state);
    }

    @Override
    public boolean onlyOpCanSetNbt() {
        return true;
    }

    boolean spent() {
        return getBlockState().getValue(MoveControllerBlock.SPENT);
    }

    boolean active() {
        return !pending.isEmpty();
    }

    boolean owns(BlockPos pos, BlockState state) {
        return state.getBlock() instanceof SuspiciousStoneBlock
                && Math.abs(worldPosition.getX() - pos.getX()) <= radius
                && Math.abs(worldPosition.getY() - pos.getY()) <= radius
                && Math.abs(worldPosition.getZ() - pos.getZ()) <= radius
                && state.getValue(SuspiciousStoneBlock.EVENT) == event
                && (groups & (1 << (state.getValue(SuspiciousStoneBlock.GROUP) - 1))) != 0;
    }

    // Only gather on activation. Freeze the actual states so edits during Dig cannot
    // cause a newly placed or reconfigured stone to be removed.
    boolean begin(ServerLevel server) {
        for (BlockPos pos : BlockPos.betweenClosed(worldPosition.offset(-radius, -radius, -radius),
                worldPosition.offset(radius, radius, radius))) {
            BlockState state = server.getBlockState(pos);
            if (owns(pos, state)) pending.put(pos.immutable(), state);
        }
        if (pending.isEmpty()) return false;
        due = server.getGameTime() + duration;
        server.scheduleTick(worldPosition, getBlockState().getBlock(), duration);
        setChanged();
        return true;
    }

    Map<BlockPos, BlockState> targets() {
        return Map.copyOf(pending);
    }

    int remaining(ServerLevel server) {
        return (int) Math.clamp(due - server.getGameTime(), 0L, 600L);
    }

    void reset() {
        pending.clear();
        due = 0;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Event", event);
        tag.putInt("Groups", groups);
        tag.putInt("Radius", radius);
        tag.putInt("Duration", duration);
        if (pending.isEmpty()) return;
        tag.putLong("Due", due);
        ListTag list = new ListTag();
        pending.forEach((pos, state) -> {
            CompoundTag entry = NbtUtils.writeBlockState(state);
            entry.putLong("Offset", pos.subtract(worldPosition).asLong());
            list.add(entry);
        });
        tag.put("Pending", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        event = Mth.clamp(tag.getInt("Event"), 1, 8);
        groups = tag.contains("Groups") ? tag.getInt("Groups") & 255 : 255;
        radius = tag.contains("Radius") ? Mth.clamp(tag.getInt("Radius"), 1, MAX_RADIUS) : MAX_RADIUS;
        duration = tag.contains("Duration") ? Mth.clamp(tag.getInt("Duration"), 1, 600) : 30;
        due = tag.getLong("Due");
        pending.clear();
        ListTag list = tag.getList("Pending", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            BlockPos pos = worldPosition.offset(BlockPos.of(entry.getLong("Offset")));
            BlockState state = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), entry);
            if (owns(pos, state)) pending.put(pos, state);
        }
    }
}
