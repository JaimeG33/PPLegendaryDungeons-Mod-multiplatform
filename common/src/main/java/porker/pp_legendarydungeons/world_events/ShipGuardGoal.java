package porker.pp_legendarydungeons.world_events;

import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.EntityEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.monster.PatrollingMonster;
import net.minecraft.world.entity.monster.Pillager;
import porker.pp_legendarydungeons.features.dungeon_combat.CombatStateHolder;

import java.util.EnumSet;

/** Keep a reanimated crossbowman near its own station, even after chunk reload. */
final class ShipGuardGoal extends Goal {
    private static final String POST = "eld_ship_post=";
    private final Pillager guard;
    private final BlockPos post;
    private int retryAt;

    static void mark(Pillager guard) {
        guard.addTag(POST + guard.level().dimension().location() + "/" + guard.blockPosition().asLong());
    }

    static void register() {
        EntityEvent.ADD.register((entity, level) -> {
            if (level instanceof ServerLevel && entity instanceof Pillager guard) {
                String prefix = POST + level.dimension().location() + "/";
                for (String tag : guard.getTags()) {
                    if (!tag.startsWith(prefix)) continue;
                    BlockPos post;
                    try {
                        post = BlockPos.of(Long.parseLong(tag.substring(prefix.length())));
                    } catch (NumberFormatException ignored) {
                        continue;
                    }
                    var goals = ((CombatStateHolder) guard).ppLegendaryDungeons$getGoalSelector();
                    goals.removeAllGoals(goal -> goal instanceof RandomStrollGoal
                            || goal instanceof PatrollingMonster.LongDistancePatrolGoal<?>
                            || goal instanceof ShipGuardGoal);
                    guard.restrictTo(post, 5);
                    goals.addGoal(2, new ShipGuardGoal(guard, post));
                    break;
                }
            }
            return EventResult.pass();
        });
    }

    private ShipGuardGoal(Pillager guard, BlockPos post) {
        this.guard = guard;
        this.post = post;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override public boolean canUse() {
        double limit = guard.getTarget() == null ? 2 : 5;
        return guard.tickCount >= retryAt && !post.closerToCenterThan(guard.position(), limit)
                && guard.level().hasChunkAt(post);
    }

    @Override public void start() {
        guard.getNavigation().moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 1.0);
        retryAt = guard.tickCount + 30;
    }

    @Override public boolean canContinueToUse() {
        return !guard.getNavigation().isDone() && !post.closerToCenterThan(guard.position(), 1.5);
    }

    @Override public void stop() {
        guard.getNavigation().stop();
    }
}
