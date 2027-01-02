package porker.pp_legendarydungeons.entities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

/** The anchor is the feet block, not the supporting block. Only idle AI uses it. */
final class PirateHome {
    private static final int RADIUS = 6;
    private static final int[] PATROL_HEIGHTS = {0, 1, -1};
    private BlockPos anchor;
    private String dimension;
    private int retryAt;
    private boolean returning;

    BlockPos position() { return anchor; }

    boolean valid(PillagerPirate p, BlockPos pos) {
        var level = p.level();
        if (pos.getY() <= level.getMinBuildHeight() || pos.getY() >= level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos)) return false;
        BlockPos floor = pos.below();
        if (!level.hasChunkAt(floor) || !level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)) return false;
        var box = p.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(pos));
        if (box.maxY > level.getMaxBuildHeight()) return false;
        // Check the scaled standing volume, ignoring temporary occupants such as the spawning player.
        for (BlockPos part : BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ)))) {
            if (!level.hasChunkAt(part) || !level.getBlockState(part).isAir()) return false;
        }
        return !level.getBlockCollisions(p, box).iterator().hasNext();
    }

    BlockPos safe(PillagerPirate p) {
        if (anchor==null || !p.level().hasChunkAt(anchor)) return null;
        return BlockPos.findClosestMatch(anchor,2,2,pos -> pos.distSqr(anchor)<=4 && valid(p,pos)
                && !p.level().getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.SOUL_CAMPFIRE)
                && !p.level().getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.CACTUS)
                && !p.level().getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)
                && !p.level().getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.CAMPFIRE)
                && p.level().noCollision(p,p.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(pos))))
                .map(BlockPos::immutable).orElse(null);
    }

    boolean assign(PillagerPirate p, BlockPos pos) {
        if (p.level().isClientSide || !valid(p,pos)) return false;
        anchor = pos.immutable();
        dimension = p.level().dimension().location().toString();
        returning = false;
        retryAt = 0;
        if (p.getTarget() == null) p.stopPiratePath();
        return true;
    }

    void initialize(PillagerPirate p) {
        if (dimension != null && !dimension.equals(p.level().dimension().location().toString())) {
            anchor = null;
            dimension = null;
            retryAt = 0;
        }
        if (anchor != null || p.tickCount < retryAt) return;
        // Spawn coordinates are known here, unlike in the entity constructor.
        if (assign(p,p.blockPosition())) return;
        retryAt = p.tickCount + 40;
        BlockPos.findClosestMatch(p.blockPosition(), 5, 4, pos -> valid(p,pos))
                .ifPresent(pos -> assign(p,pos));
    }

    void idle(PillagerPirate p) {
        if (anchor == null) return;
        var nav = p.getNavigation();
        double distance = p.distanceToSqr(Vec3.atBottomCenterOf(anchor));
        if (!returning && (distance > 64 || p.isInWater())) {
            returning = true;
            retryAt = 0;
            p.stopPiratePath();
        }
        if (returning && distance <= 4 && !p.isInWater()) {
            returning = false;
            p.stopPiratePath();
            retryAt = p.tickCount + 60;
            return;
        }
        if (p.tickCount < retryAt || !nav.isDone()) return;
        retryAt = p.tickCount + 40;
        if (!p.level().hasChunkAt(anchor)) return;
        if (returning) {
            // A blocked post can become usable again. Keep its saved coordinates.
            BlockPos.findClosestMatch(anchor, 3, 2, pos -> valid(p,pos))
                    .ifPresent(pos -> nav.moveTo(pos.getX()+.5, pos.getY(), pos.getZ()+.5, .85));
            return;
        }
        var random = p.getRandom();
        for (int i = 0; i < 10; i++) {
            int x = random.nextInt(2*RADIUS+1)-RADIUS;
            int z = random.nextInt(2*RADIUS+1)-RADIUS;
            if (x*x + z*z > RADIUS*RADIUS) continue;
            for (int y : PATROL_HEIGHTS) {
                BlockPos pos = anchor.offset(x,y,z);
                if (!valid(p,pos) || p.distanceToSqr(Vec3.atBottomCenterOf(pos)) < 4) continue;
                var path = nav.createPath(pos,0);
                if (path != null && path.canReach() && nav.moveTo(path,.55)) {
                    retryAt = p.tickCount + 80 + random.nextInt(81);
                    return;
                }
                break;
            }
        }
    }

    void save(CompoundTag combat) {
        if (anchor == null) return;
        var tag = new CompoundTag();
        tag.putInt("X",anchor.getX());
        tag.putInt("Y",anchor.getY());
        tag.putInt("Z",anchor.getZ());
        tag.putString("Dimension",dimension);
        combat.put("Home",tag);
    }

    void load(CompoundTag combat) {
        var tag = combat.getCompound("Home");
        anchor = null;
        dimension = null;
        returning = false;
        retryAt = 0;
        if (tag.contains("X",Tag.TAG_INT) && tag.contains("Y",Tag.TAG_INT) && tag.contains("Z",Tag.TAG_INT)) {
            anchor = new BlockPos(tag.getInt("X"),tag.getInt("Y"),tag.getInt("Z"));
            dimension = tag.getString("Dimension");
        }
    }
}
