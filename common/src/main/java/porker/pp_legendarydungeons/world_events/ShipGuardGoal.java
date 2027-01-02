package porker.pp_legendarydungeons.world_events;

import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.EntityEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.monster.PatrollingMonster;
import net.minecraft.world.entity.monster.AbstractIllager;
import porker.pp_legendarydungeons.entities.PirateMoveControl;
import porker.pp_legendarydungeons.features.dungeon_combat.CombatStateHolder;

import java.util.EnumSet;

/** Keep reanimated ship crew near their own stations, even after chunk reload. */
final class ShipGuardGoal extends Goal {
    private static final String POST = "eld_ship_post=";
    private final AbstractIllager guard;
    private final BlockPos post;
    private int retryAt;

    static void mark(AbstractIllager guard) {
        guard.addTag(POST + guard.level().dimension().location() + "/" + guard.blockPosition().asLong());
    }

    static void register() {
        EntityEvent.ADD.register((entity, level) -> {
            if (level instanceof ServerLevel && entity instanceof AbstractIllager guard) {
                String prefix = POST + level.dimension().location() + "/";
                for (String tag : guard.getTags()) {
                    if (!tag.startsWith(prefix)) continue;
                    BlockPos post;
                    try {
                        post = BlockPos.of(Long.parseLong(tag.substring(prefix.length())));
                    } catch (NumberFormatException ignored) {
                        continue;
                    }
                    var holder = (CombatStateHolder) guard;
                    holder.ppLegendaryDungeons$setMoveControl(new PirateMoveControl(guard));
                    var goals = holder.ppLegendaryDungeons$getGoalSelector();
                    goals.removeAllGoals(goal -> goal instanceof RandomStrollGoal
                            || goal instanceof PatrollingMonster.LongDistancePatrolGoal<?>
                            || goal instanceof ShipGuardGoal);
                    guard.restrictTo(post, 5);
                    goals.addGoal(1, new ShipGuardGoal(guard, post));
                    break;
                }
            }
            return EventResult.pass();
        });
    }

    private ShipGuardGoal(AbstractIllager guard, BlockPos post) {
        this.guard = guard;
        this.post = post;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override public boolean canUse() {
        double limit = guard.getTarget() == null ? 2 : 5;
        return !post.closerToCenterThan(guard.position(), limit)
                && guard.level().hasChunkAt(post);
    }

    @Override public void start() {
        guard.getNavigation().stop();
        retryAt = guard.tickCount;
    }

    @Override public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override public void tick() {
        double x = post.getX() + 0.5;
        double z = post.getZ() + 0.5;
        if (guard.tickCount >= retryAt) {
            guard.getNavigation().moveTo(x, post.getY(), z, 1.0);
            retryAt = guard.tickCount + 30;
        }
        // Ground navigation may have no route from open water back onto the deck.
        if (guard.isInWater() && guard.getNavigation().isDone()) {
            guard.getMoveControl().setWantedPosition(x, guard.getY(), z, 1.0);
        }
    }

    @Override public boolean canContinueToUse() {
        double limit = guard.getTarget() == null ? 1.5 : 4;
        return guard.level().hasChunkAt(post) && !post.closerToCenterThan(guard.position(), limit);
    }

    @Override public void stop() {
        guard.getNavigation().stop();
        if (guard.getMoveControl() instanceof PirateMoveControl control) control.stopSteering();
    }
}
