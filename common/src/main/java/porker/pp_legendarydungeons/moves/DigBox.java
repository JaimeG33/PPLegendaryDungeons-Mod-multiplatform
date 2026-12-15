package porker.pp_legendarydungeons.moves;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import porker.pp_legendarydungeons.dungeon_rules.DungeonRuleZoneBounds;

import java.util.Set;

/** Controller-local block coordinates, authored facing north just like dungeon rule zones. */
record DigBox(int x, int y, int z, int width, int height, int depth) {
    // Discovery and conflict checks search this far from a Pokémon or stone.
    static final int REACH = 16;
    private static final int MAX_BLOCKS = 17 * 17 * 17; // Largest existing directional passage.
    private static final Set<String> FIELDS = Set.of("OffsetX", "OffsetY", "OffsetZ", "SizeX", "SizeY", "SizeZ");

    static DigBox read(Tag source) {
        if (!(source instanceof CompoundTag tag)) return null;
        for (String key : tag.getAllKeys()) {
            if (!FIELDS.contains(key) || !tag.contains(key, Tag.TAG_INT)) return null;
        }
        DigBox box = new DigBox(tag.getInt("OffsetX"), tag.getInt("OffsetY"), tag.getInt("OffsetZ"),
                tag.getInt("SizeX"), tag.getInt("SizeY"), tag.getInt("SizeZ"));
        return validAxis(box.x, box.width) && validAxis(box.y, box.height) && validAxis(box.z, box.depth)
                && box.width * box.height * box.depth <= MAX_BLOCKS ? box : null;
    }

    private static boolean validAxis(int offset, int size) {
        return offset >= -REACH && offset <= REACH && size > 0 && size <= REACH - offset + 1;
    }

    BoundingBox resolve(BlockPos origin, BlockState state) {
        // Mirroring reverses local X in addition to the change in facing.
        int minX = state.getValue(MoveControllerBlock.MIRRORED) ? 1 - x - width : x;
        var bounds = DungeonRuleZoneBounds.fromLocalBox(origin, state.getValue(MoveControllerBlock.FACING),
                minX, y, z, width, height, depth);
        return BoundingBox.fromCorners(bounds.minPos(), bounds.maxPos());
    }
}
