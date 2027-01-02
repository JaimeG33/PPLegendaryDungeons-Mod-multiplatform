package porker.pp_legendarydungeons.entities;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;
import java.util.*;

final class PirateTactics {
    static final class History {
        final Deque<Long> shots = new ArrayDeque<>(), blows = new ArrayDeque<>();
        int far, very, total, fresh, samples, distant, extreme, near;
        long seen, lastShot = -1000;
        boolean close, countered;

        void resetWindow() { samples = distant = extreme = near = 0; }
        void resetRange() { far = very = total = 0; resetWindow(); }
        boolean pressure() { return shots.size() >= 3; }
        boolean melee() { return close && blows.size() >= 3; }
        boolean assault() { return pressure() && (very >= 5 || total >= 10); }

        void sample(double distance, boolean known) {
            if (known && distance >= 12) distant++;
            if (known && distance >= 18) extreme++;
            if (known && distance <= 5) near++;
            if (++samples == 10) {
                far = distant >= 7 ? far + 1 : 0;
                very = extreme >= 7 ? very + 1 : 0;
                if (far > 0) total++;
                close = near >= 7;
                resetWindow();
            }
        }
    }

    private final LinkedHashMap<UUID,History> histories = new LinkedHashMap<>(32,.75f,true);
    History current;
    LivingEntity opponent;
    int idle, throwWait, pending, counterWait, sampleTicks;
    boolean fortified, request, retreat, elevated, blocking, usingWeapon;
    double side;

    private History history(Player player) {
        History h = histories.computeIfAbsent(player.getUUID(), id -> new History());
        if (histories.size() > 32) histories.remove(histories.keySet().iterator().next());
        h.seen = player.level().getGameTime();
        return h;
    }

    void hit(DamageSource source) {
        if (!(source.getEntity() instanceof Player player)) return;
        boolean ranged = source.getDirectEntity() instanceof AbstractArrow;
        if (!ranged && !source.is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)) return;
        History h = history(player);
        Deque<Long> hits = ranged ? h.shots : h.blows;
        hits.addLast(h.seen);
        if (hits.size() > 3) hits.removeFirst();
        if (ranged) {
            h.fresh++;
            h.lastShot = h.seen;
        }
    }

    void roll(PillagerPirate p, float chance) {
        if (pending == 0 && throwWait == 0 && medium(p) && p.getRandom().nextFloat() < chance) pending = 40;
    }

    boolean medium(PillagerPirate p) {
        return opponent != null && p.distanceToSqr(opponent) > 25 && p.distanceToSqr(opponent) < 144
                && p.hasLineOfSight(opponent);
    }

    void tick(PillagerPirate p, LivingEntity target, boolean assault) {
        long now = p.level().getGameTime();
        if (throwWait > 0) throwWait--;
        if (counterWait > 0) counterWait--;
        if (pending > 0) pending--;
        if (target != opponent) {
            if (current != null) current.resetWindow();
            opponent = target;
            pending = sampleTicks = 0;
            request = false;
            side = 0;
            elevated = retreat = false;
        }
        histories.entrySet().removeIf(e -> now - e.getValue().seen >= 600
                || !Optional.ofNullable(p.level().getPlayerByUUID(e.getKey())).map(Player::isAlive).orElse(false));
        current = target instanceof Player player ? history(player) : null;
        if (target == null) {
            if (++idle >= PirateTuning.FORTIFY_RESET) fortified = false;
            return;
        }
        idle = 0;
        if (!medium(p)) pending = 0;
        blocking = target.isBlocking();
        usingWeapon = target.isUsingItem() && target.getUseItem().getItem() instanceof net.minecraft.world.item.ProjectileWeaponItem;
        Vec3 delta = target.position().subtract(p.position());
        Vec3 forward = Vec3.directionFromRotation(0, p.yBodyRot);
        Vec3 unit = new Vec3(delta.x,0,delta.z).normalize();
        double alignment = forward.dot(unit) < 0 ? 0 : forward.x * unit.z - forward.z * unit.x;
        side += ((p.isLeftHanded() ? -alignment : alignment) - side) / 8;
        retreat = target.getDeltaMovement().dot(unit) > .08;
        if (p.tickCount % 10 == 0) {
            var path = p.getNavigation().getPath();
            elevated = delta.y > 2 && (path == null || !path.canReach());
        }
        if (current != null) {
            current.shots.removeIf(time -> now - time >= 300);
            current.blows.removeIf(time -> now - time >= 300);
            if (!assault && ++sampleTicks % 10 == 0) {
                current.sample(delta.length(), p.hasLineOfSight(target) || now - current.lastShot < 10);
                if (sampleTicks == 100) {
                    sampleTicks = 0;
                    roll(p,PirateTuning.THROW_CHANCE);
                }
            }
        }
    }

    String inspect() {
        return " blocking=" + blocking + " usingBow=" + usingWeapon + " side=" + Math.round(side*100) + " fortify=" + fortified + " requested=" + request
                + (current == null ? "" : " far/very/total=" + current.far + "/" + current.very + "/" + current.total
                + " shots=" + current.shots.size() + " meleeHits=" + current.blows.size());
    }
}
