package porker.pp_legendarydungeons.features.dungeon_combat;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.UUID;

/** Runtime state lives on the loaded mob. The existing encounter managers drive it. */
public final class NativeDungeonCombat {
    private enum State { IDLE, PURSUING, ATTACKING, RETURNING, SUSPENDED }

    // Cobblemon's stock melee task inflates the attacker's hitbox by this default range.
    private static final double MELEE_RANGE = 0.75;
    private static final double VERTICAL_MELEE_RANGE = 0.5;

    private final Mob mob;
    private final CombatActor actor;
    private final boolean pokemon;
    private State state = State.IDLE;
    private LivingEntity target;
    private Path ownedPath;
    private Vec3 destination;
    private String reason;
    private long nextAttack;
    private long nextPath;
    private long nextDiscovery;
    private long lastProgressTick;
    private Vec3 progressPosition;
    private UUID deferredTarget;
    private long deferUntil;
    private boolean striking;
    private boolean observedNativeTarget;
    private EncounterTargetGoal encounterGoal;
    private ReturnHomeGoal returnGoal;

    private NativeDungeonCombat(Mob mob, CombatActor actor) {
        this.mob = mob;
        this.actor = actor;
        this.pokemon = mob instanceof PokemonEntity;
        if (!pokemon) {
            encounterGoal = new EncounterTargetGoal();
            returnGoal = new ReturnHomeGoal();
            CombatStateHolder holder = (CombatStateHolder) mob;
            holder.ppLegendaryDungeons$getTargetSelector().addGoal(0, encounterGoal);
            holder.ppLegendaryDungeons$getGoalSelector().addGoal(1, returnGoal);
        }
    }

    public static NativeDungeonCombat get(Mob mob) {
        return ((CombatStateHolder) mob).ppLegendaryDungeons$getNativeCombat();
    }

    public static boolean update(Mob mob) {
        CombatStateHolder holder = (CombatStateHolder) mob;
        NativeDungeonCombat combat = holder.ppLegendaryDungeons$getNativeCombat();
        if (combat == null) {
            CombatActor actor = CombatActor.of(mob);
            if (actor == null) return false;
            combat = new NativeDungeonCombat(mob, actor);
            holder.ppLegendaryDungeons$setNativeCombat(combat);
        }
        return combat.tick(mob.level().getGameTime());
    }

    public static void detach(Mob mob) {
        NativeDungeonCombat combat = get(mob);
        if (combat == null) return;
        combat.release();
        if (combat.encounterGoal != null) {
            CombatStateHolder holder = (CombatStateHolder) mob;
            holder.ppLegendaryDungeons$getTargetSelector().removeGoal(combat.encounterGoal);
            holder.ppLegendaryDungeons$getGoalSelector().removeGoal(combat.returnGoal);
        }
        ((CombatStateHolder) mob).ppLegendaryDungeons$setNativeCombat(null);
    }

    public LivingEntity target() {
        return target;
    }

    public String status() {
        return state.name();
    }

    public String reason() {
        return reason;
    }

    public boolean ownsMovement() {
        return state == State.PURSUING || state == State.ATTACKING || state == State.RETURNING;
    }

    public boolean isStriking() {
        return striking;
    }

    private CombatProfiles.Role role() {
        return CombatProfiles.resolve(actor.assignment(), pokemon);
    }

    /** The vanilla setter calls this before accepting a non-null candidate. */
    public static boolean rejectsTarget(Mob mob, LivingEntity candidate) {
        if (candidate == null || !(mob.level() instanceof ServerLevel)) return false;
        NativeDungeonCombat combat = get(mob);
        if (combat != null) {
            if (combat.pokemon && mob instanceof PokemonEntity pokemon) {
                return pokemon.getOwnerUUID() == null && !pokemon.getPokemon().isPlayerOwned();
            }
            return combat.rejection(candidate, candidate != mob.getTarget(), true) != null;
        }

        CombatActor actor = CombatActor.of(mob);
        if (actor == null) return false;
        if (mob instanceof PokemonEntity pokemon) {
            return pokemon.getOwnerUUID() == null && !pokemon.getPokemon().isPlayerOwned();
        }
        var role = CombatProfiles.resolve(actor.assignment(), false);
        return CombatEligibility.suspension(mob, actor, role) != null
                || CombatEligibility.rejection(mob, actor, role, candidate, true, true) != null;
    }

    private String rejection(LivingEntity victim, boolean acquiring, boolean nativeTarget) {
        var role = role();
        String suspended = CombatEligibility.suspension(mob, actor, role);
        return suspended != null ? suspended : CombatEligibility.rejection(mob, actor, role, victim, acquiring, nativeTarget);
    }

    /** Before vanilla goal processing, invalidate a target that became illegal since the last tick. */
    public static void validateNativeTarget(Mob mob) {
        LivingEntity current = mob.getTarget();
        if (current == null || mob instanceof PokemonEntity) return;
        NativeDungeonCombat combat = get(mob);
        if (combat != null) {
            String invalid = combat.rejection(current, false, true);
            if (invalid != null) {
                combat.reason = invalid;
                combat.target = null;
                mob.setTarget(null);
            }
        } else if (rejectsTarget(mob, current)) {
            mob.setTarget(null);
        }
    }

    private boolean tick(long tick) {
        var role = role();
        String suspended = CombatEligibility.suspension(mob, actor, role);
        if (suspended != null) {
            release();
            reason = suspended;
            state = State.SUSPENDED;
            return false;
        }
        if (state == State.SUSPENDED) {
            state = State.IDLE;
            reason = null;
        }

        if (pokemon && mob.getTarget() != null) {
            mob.setTarget(null);
        }
        if (!pokemon) {
            LivingEntity accepted = mob.getTarget();
            if (accepted != null) {
                target = accepted;
            } else if (observedNativeTarget) {
                target = null;
                nextDiscovery = tick + 10;
            }
            observedNativeTarget = accepted != null;
        }
        if (target != null) {
            String invalid = CombatEligibility.rejection(mob, actor, role, target, false, !pokemon);
            if (invalid != null) {
                release();
                reason = invalid;
            }
        }

        Vec3 home = Vec3.atBottomCenterOf(actor.home());
        double radius = role.aggression().homeRadius();
        if (target == null && mob.distanceToSqr(home) > radius * radius) {
            state = State.RETURNING;
            if (pokemon) navigate(home, role.aggression().returnSpeed(), tick);
            return false;
        }
        if (state == State.RETURNING) {
            stopOwnedPath();
        }

        int interval = role.aggression().updateIntervalTicks();
        if (target == null && tick >= nextDiscovery
                && Math.floorMod(tick, interval) == Math.floorMod(mob.getUUID().hashCode(), interval)) {
            if (mob.getTags().contains("eld_assist")) {
                for (var ally : mob.level().getEntitiesOfClass(Mob.class,mob.getBoundingBox().inflate(32),
                        other -> other!=mob && other.getTags().contains("eld_assist"))) {
                    if (ally.getTags().stream().noneMatch(tag -> tag.startsWith("eld_team_") && mob.getTags().contains(tag))) continue;
                    var other=CombatActor.of(ally);
                    if (other==null || !actor.sharesEncounter(other)) continue;
                    var support=NativeDungeonCombat.get(ally);
                    if (support==null || support.target==null || support.role()==null
                            || !role.faction().equals(support.role().faction())) continue;
                    if (rejection(support.target,true,false)==null) {
                        target=support.target;
                        break;
                    }
                }
            }
            if (target==null) target = findTarget(role, tick);
            if (target != null) {
                reason = null;
                progressPosition = mob.position();
                lastProgressTick = tick;
            }
        }
        if (target == null) {
            state = State.IDLE;
            return false;
        }

        if (!pokemon) {
            state = mob.getTarget() == null ? State.IDLE : State.PURSUING;
            return mob.getTarget() != null;
        }

        if (mob.getBoundingBox().inflate(MELEE_RANGE, VERTICAL_MELEE_RANGE, MELEE_RANGE)
                .intersects(target.getBoundingBox()) && mob.getSensing().hasLineOfSight(target)) {
            state = State.ATTACKING;
            lastProgressTick = tick;
            stopOwnedPath();
            mob.getLookControl().setLookAt(target);
            if (tick >= nextAttack && rejection(target, false, false) == null) {
                nextAttack = tick + 20;
                striking = true;
                try {
                    mob.doHurtTarget(target);
                } finally {
                    striking = false;
                }
            }
        } else {
            state = State.PURSUING;
            if (progressPosition == null || mob.distanceToSqr(progressPosition) >= 0.25) {
                progressPosition = mob.position();
                lastProgressTick = tick;
            }
            if (tick - lastProgressTick >= 40) {
                deferredTarget = target.getUUID();
                deferUntil = tick + 60;
                release();
                reason = "pursuit stalled";
                state = State.IDLE;
                return false;
            }
            navigate(target.position(), 1.0, tick);
        }
        return true;
    }

    private LivingEntity findTarget(CombatProfiles.Role role, long tick) {
        double range = role.aggression().detectionRange();
        if (range <= 0) return null;
        ServerLevel level = (ServerLevel) mob.level();
        var candidates = level.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(range),
                candidate -> !(tick < deferUntil && candidate.getUUID().equals(deferredTarget))
                        && CombatEligibility.rejection(mob, actor, role, candidate, true, false) == null);
        double bestDistance = Double.POSITIVE_INFINITY;
        LivingEntity best = null;
        for (LivingEntity candidate : candidates) {
            double distance = mob.distanceToSqr(candidate);
            if (distance < bestDistance) {
                best = candidate;
                bestDistance = distance;
            }
        }
        if (best == null && reason == null) reason = "no eligible candidate in range";
        return best;
    }

    private void navigate(Vec3 point, double speed, long tick) {
        var navigation = mob.getNavigation();
        if (tick < nextPath || (!navigation.isDone() && destination != null
                && navigation.getPath() == ownedPath && destination.distanceToSqr(point) < 1.0)) return;
        nextPath = tick + 10;
        destination = point;
        ownedPath = navigation.moveTo(point.x, point.y, point.z, speed) ? navigation.getPath() : null;
    }

    private void stopOwnedPath() {
        if (ownedPath != null && mob.getNavigation().getPath() == ownedPath) {
            mob.getNavigation().stop();
        }
        ownedPath = null;
        destination = null;
    }

    private void release() {
        target = null;
        stopOwnedPath();
        if (mob.getTarget() != null) mob.setTarget(null);
    }

    private final class ReturnHomeGoal extends Goal {
        private ReturnHomeGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return state == State.RETURNING && mob.getTarget() == null
                    && CombatEligibility.suspension(mob, actor, role()) == null;
        }

        @Override
        public void tick() {
            var role = role();
            if (role != null && canUse()) {
                navigate(Vec3.atBottomCenterOf(actor.home()), role.aggression().returnSpeed(),
                        mob.level().getGameTime());
            }
        }

        @Override
        public void stop() {
            stopOwnedPath();
        }
    }

    private final class EncounterTargetGoal extends Goal {
        private LivingEntity claimed;

        private EncounterTargetGoal() {
            setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            return mob.getTarget() == null && target != null && mob.level().getGameTime() >= nextDiscovery
                    && rejection(target, false, false) == null;
        }

        @Override
        public void start() {
            mob.setTarget(target);
            claimed = mob.getTarget() == target ? target : null;
            if (claimed == null) {
                reason = "native target setter rejected encounter candidate";
                target = null;
                nextDiscovery = mob.level().getGameTime() + 10;
            }
        }

        @Override
        public boolean canContinueToUse() {
            return claimed != null && mob.getTarget() == claimed && rejection(claimed, false, false) == null;
        }

        @Override
        public void stop() {
            if (claimed != null && mob.getTarget() == claimed) mob.setTarget(null);
            if (target == claimed) target = null;
            claimed = null;
            nextDiscovery = mob.level().getGameTime() + 10;
        }
    }
}
