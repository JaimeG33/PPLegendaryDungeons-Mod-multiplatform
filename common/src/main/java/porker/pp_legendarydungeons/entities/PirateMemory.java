package porker.pp_legendarydungeons.entities;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static porker.pp_legendarydungeons.entities.PirateTuning.*;

final class PirateMemory {
    private final Map<UUID, Long> attackers = new HashMap<>();
    int enemies, melee, ranged, reuse;
    boolean unlocked, drankSpeed, hadSpeed, healed;

    void attacked(LivingEntity attacker, long now) {
        if (!(attacker instanceof Player)) attackers.put(attacker.getUUID(), now);
    }

    boolean eligible(PillagerPirate p, LivingEntity e) {
        return e != null && e.isAlive() && e.level() == p.level() && p.canAttack(e)
                && !p.isAlliedTo(e) && p.distanceToSqr(e) <= PURSUIT * PURSUIT
                && (e instanceof Player player ? !player.isCreative() && !player.isSpectator()
                : attackers.containsKey(e.getUUID()));
    }

    void scan(PillagerPirate p, ServerLevel level) {
        long now = level.getGameTime();
        enemies = 0;
        LivingEntity best = null;
        double score = Double.MAX_VALUE;
        attackers.entrySet().removeIf(entry -> now - entry.getValue() >= REMEMBER
                || !(level.getEntity(entry.getKey()) instanceof LivingEntity e) || !e.isAlive());
        for (var entry : attackers.entrySet()) {
            if (!(level.getEntity(entry.getKey()) instanceof LivingEntity e) || !eligible(p, e)) continue;
            enemies++;
            long age = now - entry.getValue();
            double rank = age < RETALIATE ? age - RETALIATE : 3000 + p.distanceToSqr(e);
            if (rank < score) {
                best = e;
                score = rank;
            }
        }
        for (Player player : level.players()) {
            if (!eligible(p, player)) continue;
            double distance = p.distanceToSqr(player);
            if (distance <= RANGE * RANGE) enemies++;
            double rank = distance + (p.hasLineOfSight(player) ? 0 : 1500);
            if (rank < score) {
                best = player;
                score = rank;
            }
        }
        p.setTarget(best);
        checkUnlock();
    }

    void checkUnlock() {
        if (enemies > 0 && melee + ranged >= threshold(enemies)) unlocked = true;
    }

    void save(CompoundTag tag) {
        tag.putInt("MeleeBlocks", melee);
        tag.putInt("RangedBlocks", ranged);
        tag.putBoolean("Unlocked", unlocked);
        tag.putBoolean("DrankSpeed", drankSpeed);
        tag.putBoolean("HadSpeed", hadSpeed);
        tag.putBoolean("Healed", healed);
        tag.putInt("Reuse", reuse);
    }

    void load(CompoundTag tag) {
        attackers.clear();
        enemies = 0;
        melee = tag.getInt("MeleeBlocks");
        ranged = tag.getInt("RangedBlocks");
        unlocked = tag.getBoolean("Unlocked");
        drankSpeed = tag.getBoolean("DrankSpeed");
        hadSpeed = tag.getBoolean("HadSpeed");
        healed = tag.getBoolean("Healed");
        reuse = tag.getInt("Reuse");
    }
}
