package porker.pp_legendarydungeons.moves;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.blocks.SuspiciousStoneBlock;
import porker.pp_legendarydungeons.setup.ModBlockEntities;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class MoveController extends BlockEntity {
    static final int MAX_RADIUS = 6;
    private static final int MAX_DEPTH = DigBox.REACH;
    private static final int MAX_SIDE = 8;
    private int depth = MAX_DEPTH;
    private int halfWidth = MAX_RADIUS;
    private int below = 1;
    private int above = MAX_SIDE;
    private static final List<String> DEFAULT_MOVES = List.of("dig", "rocksmash");
    private String action = "excavate";
    private List<String> acceptedMoves = DEFAULT_MOVES;
    private int event = 1;
    private int groups = 255;
    private int radius = MAX_RADIUS;
    private int duration = 30;
    private DigBox affectedBox;
    private DigBox inputBox;
    private boolean validBoxes = true;
    // Keep the exact builder settings, including invalid tags for inspection and repair.
    private final CompoundTag settings = new CompoundTag();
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

    BlockPos marker() {
        return MoveControllerBlock.marker(worldPosition, getBlockState());
    }

    String action() {
        return action;
    }

    List<String> acceptedMoves() {
        return acceptedMoves;
    }

    boolean configured() {
        return validBoxes && !acceptedMoves.isEmpty() && EnvironmentalMoves.supports(action);
    }

    BoundingBox inputBounds() {
        return inputBox == null ? null : inputBox.resolve(worldPosition, getBlockState());
    }

    BoundingBox bounds() {
        BlockState state = getBlockState();
        if (affectedBox != null) return affectedBox.resolve(worldPosition, state);
        if (!state.getValue(MoveControllerBlock.DIRECTIONAL)) {
            return BoundingBox.fromCorners(worldPosition.offset(-radius, -radius, -radius),
                    worldPosition.offset(radius, radius, radius));
        }
        Direction forward = state.getValue(MoveControllerBlock.FACING);
        Direction right = forward.getClockWise();
        return BoundingBox.fromCorners(worldPosition.relative(right, -halfWidth).below(below),
                worldPosition.relative(forward, depth).relative(right, halfWidth).above(above));
    }

    boolean owns(BlockPos pos, BlockState state) {
        return validBoxes && matches(state) && bounds().isInside(pos);
    }

    boolean matches(BlockState state) {
        return state.getBlock() instanceof SuspiciousStoneBlock
                && state.getValue(SuspiciousStoneBlock.EVENT) == event
                && (groups & (1 << (state.getValue(SuspiciousStoneBlock.GROUP) - 1))) != 0;
    }

    // Only gather on activation. Freeze the actual states so edits during Dig cannot
    // cause a newly placed or reconfigured stone to be removed.
    boolean begin(ServerLevel server, BoundingBox box) {
        if (!configured()) return false;
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(),
                box.maxX(), box.maxY(), box.maxZ())) {
            BlockState state = server.getBlockState(pos);
            if (matches(state)) pending.put(pos.immutable(), state);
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
        tag.merge(settings);
        if (getBlockState().getValue(MoveControllerBlock.DIRECTIONAL)) {
            tag.putInt("Depth", depth);
            tag.putInt("HalfWidth", halfWidth);
            tag.putInt("Below", below);
            tag.putInt("Above", above);
        }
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
        depth = tag.contains("Depth") ? Mth.clamp(tag.getInt("Depth"), 1, MAX_DEPTH) : MAX_DEPTH;
        halfWidth = tag.contains("HalfWidth") ? Mth.clamp(tag.getInt("HalfWidth"), 0, MAX_SIDE) : MAX_RADIUS;
        below = tag.contains("Below") ? Mth.clamp(tag.getInt("Below"), 0, MAX_SIDE) : 1;
        above = tag.contains("Above") ? Mth.clamp(tag.getInt("Above"), 0, MAX_SIDE) : MAX_SIDE;
        // Preserve explicit settings verbatim. Only missing fields inherit legacy defaults.
        for (String key : List.of("Action", "AcceptedMoves")) {
            if (tag.contains(key)) settings.put(key, tag.get(key).copy());
            else settings.remove(key);
        }
        action = tag.contains("Action") ? tag.getString("Action") : "excavate";
        acceptedMoves = tag.contains("AcceptedMoves")
                ? tag.getList("AcceptedMoves", Tag.TAG_STRING).stream().map(Tag::getAsString)
                        .map(String::trim).filter(id -> !id.isEmpty()).distinct().toList()
                : DEFAULT_MOVES;
        if (!EnvironmentalMoves.supports(action) || acceptedMoves.isEmpty()) {
            LegendaryDungeons.LOGGER.warn("Invalid Action or AcceptedMoves at {}. Controller disabled.", worldPosition);
        }
        validBoxes = true;
        affectedBox = loadBox(tag, "AffectedBox");
        inputBox = loadBox(tag, "InputBox");
        due = tag.getLong("Due");
        pending.clear();
        if (!configured() || !tag.contains("Pending", Tag.TAG_LIST)) return;
        BoundingBox box = bounds();
        ListTag list = tag.getList("Pending", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            BlockPos pos = worldPosition.offset(BlockPos.of(entry.getLong("Offset")));
            BlockState state = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), entry);
            // Never restore a partial passage if the box or group mask was edited mid-Dig.
            if (!box.isInside(pos) || !matches(state)) {
                pending.clear();
                due = 0;
                return;
            }
            pending.put(pos, state);
        }
    }

    private DigBox loadBox(CompoundTag tag, String key) {
        Tag value = tag.get(key);
        if (value == null) {
            settings.remove(key);
            return null;
        }
        settings.put(key, value.copy());
        DigBox box = DigBox.read(value);
        if (box == null) {
            validBoxes = false;
            LegendaryDungeons.LOGGER.warn("[Dig] Invalid {} at {}. Controller disabled until corrected.", key, worldPosition);
        }
        return box;
    }
}
