package porker.pp_legendarydungeons.tidal;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

record Current(BlockPos source, Direction face, boolean pull, int length) {
    AABB bounds() {
        return new AABB(source.relative(face)).minmax(new AABB(source.relative(face, length)));
    }

    Direction flow() { return pull ? face.getOpposite() : face; }

    static boolean eligible(Entity entity) {
        if (!entity.isAlive() || entity.isSpectator()) return false;
        if (entity instanceof Player player && player.getAbilities().flying) return false;
        return entity instanceof LivingEntity || entity instanceof ItemEntity
                || entity instanceof ExperienceOrb || entity instanceof Boat;
    }

    // One contribution per direction, even for entities straddling adjacent lanes.
    static final class Motion {
        private final EnumSet<Direction> directions = EnumSet.noneOf(Direction.class);
        private double height;
        private double nearest = Double.MAX_VALUE;

        void include(Current current, Entity entity) {
            directions.add(current.flow());
            if (current.face.getAxis().isHorizontal()) {
                double y = current.source.getY() + 0.5;
                double distance = Math.abs(y - entity.getBoundingBox().getCenter().y);
                if (distance < nearest || (distance == nearest && y < height)) {
                    nearest = distance;
                    height = y;
                }
            }
        }

        void apply(Entity entity) {
            if (directions.isEmpty()) return;
            if (!entity.level().isClientSide && entity instanceof LivingEntity living) {
                // Compensate for the normal underwater tick and replenish four air.
                living.setAirSupply(Math.min(living.getMaxAirSupply(), living.getAirSupply() + 5));
            }
            if (entity.isPassenger()) return;
            int x = component(Direction.EAST);
            int y = component(Direction.UP);
            int z = component(Direction.SOUTH);
            if (y != 0) {
                BlockPos above = BlockPos.containing(entity.getX(), entity.getBoundingBox().maxY, entity.getZ());
                if (entity.level().getBlockState(above).isAir()) entity.onAboveBubbleCol(y < 0);
                else entity.onInsideBubbleColumn(y < 0);
            }
            if (x == 0 && z == 0) return;
            Vec3 velocity = entity.getDeltaMovement();
            Vec3 axis = new Vec3(x, 0, z).normalize();
            double speed = velocity.dot(axis);
            double cap = Math.sqrt(Math.max(0, 0.49 - velocity.y * velocity.y));
            velocity = velocity.add(axis.scale(Math.min(0.1, cap - speed)));
            if (y == 0 && !(entity instanceof Boat) && Math.abs(velocity.y) < 0.1
                    && !entity.isShiftKeyDown()) {
                double offset = height - entity.getBoundingBox().getCenter().y;
                velocity = new Vec3(velocity.x, velocity.y * 0.45 + offset * 0.06, velocity.z);
            }
            entity.setDeltaMovement(velocity);
            entity.resetFallDistance();
        }

        private int component(Direction positive) {
            return (directions.contains(positive) ? 1 : 0) - (directions.contains(positive.getOpposite()) ? 1 : 0);
        }
    }
}
