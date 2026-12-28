package porker.pp_legendarydungeons.world_events;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

final class ShipPlacement {
    static BoundingBox bounds(BlockPos pos) {
        return BoundingBox.fromCorners(pos,pos.offset(8,9,15));
    }

    static boolean available(ServerLevel level, BlockPos pos, boolean ocean) {
        var max = pos.offset(8,9,15);
        if (!level.hasChunksAt(pos.offset(-1,0,-1),max.offset(1,0,1))
                || level.isOutsideBuildHeight(pos) || level.isOutsideBuildHeight(max)
                || !level.getWorldBorder().isWithinBounds(pos) || !level.getWorldBorder().isWithinBounds(max)
                || level.players().stream().anyMatch(p -> p.getBoundingBox().intersects(AABB.of(bounds(pos))))) return false;
        for (var at : BlockPos.betweenClosed(pos,max)) {
            var state = level.getBlockState(at);
            if (state.getDestroySpeed(level,at)<0) return false;
            if (ocean && (at.getY()<=pos.getY()+2 ? !state.is(Blocks.WATER) : !state.isAir())) return false;
            if (state.hasBlockEntity() && (!(level.getBlockEntity(at) instanceof RandomizableContainerBlockEntity box)
                    || box.getLootTable()!=null || !box.isEmpty() || !state.is(Blocks.CHEST)
                    || state.getValue(ChestBlock.TYPE)!=net.minecraft.world.level.block.state.properties.ChestType.SINGLE))
                return false;
        }
        return true;
    }

    static void place(ServerLevel level, BlockPos pos, CompoundTag snapshot) {
        var placement = RuntimeTemplate.resolve(level, snapshot, pos, Rotation.NONE, Mirror.NONE);
        if (!placement.template().getSize().equals(new net.minecraft.core.Vec3i(9,9,16)))
            throw new IllegalArgumentException("Pirate fixture requires a 9x9x16 wreck");
        // The vanilla wreck omits exterior air. Rebuild the reserved volume at its original waterline.
        for (var at : BlockPos.betweenClosed(pos,pos.offset(8,8,15))) {
            var target = at.getY()<=pos.getY()+2 ? Blocks.WATER : Blocks.AIR;
            if (!level.getBlockState(at).is(target) && !level.setBlock(at,target.defaultBlockState(), 2|16|32))
                throw new IllegalStateException("Cannot clear wreck footprint at "+at);
        }
        placement.apply(level);
    }
}
