package porker.pp_legendarydungeons.entities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.projectile.EvokerFangs;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static porker.pp_legendarydungeons.entities.PirateTuning.*;

final class PirateSpells {
    enum Opportunity { NONE, FANGS, VEXES }

    Opportunity available(double distanceSquared) {
        if (distanceSquared > RANGE * RANGE) return Opportunity.NONE;
        if (fighting >= FIRST_VEX && summon == 0 && count() < MAX_VEX) return Opportunity.VEXES;
        if (fighting >= FIRST_FANGS && fangs == 0 && distanceSquared <= 400) return Opportunity.FANGS;
        return Opportunity.NONE;
    }

    int fangs, summon, fighting;
    private final Map<UUID, Long> owned = new HashMap<>();

    int count() { return owned.size(); }
    boolean owns(Entity e) { return owned.containsKey(e.getUUID()); }

    void tick(PillagerPirate p, ServerLevel level, boolean engaged) {
        if (fangs > 0) fangs--;
        if (summon > 0) summon--;
        fighting = engaged ? Math.min(FIRST_VEX, fighting + 1) : 0;
        // Reserve unloaded summons' slots until their absolute expiry.
        owned.entrySet().removeIf(entry -> {
            Entity entity = level.getEntity(entry.getKey());
            if (level.getGameTime() >= entry.getValue()) {
                if (entity instanceof Vex) entity.discard();
                return true;
            }
            if (entity instanceof Vex vex) {
                if (!vex.isAlive()) return true;
                if (vex.getOwner() != p) vex.setOwner(p);
                if (vex.getTarget() != p.getTarget()) vex.setTarget(p.getTarget());
            }
            return false;
        });
    }

    void summon(PillagerPirate p, ServerLevel level) {
        int slots = MAX_VEX - count();
        for (int i = 0; i < slots; i++) {
            var random = p.getRandom();
            BlockPos pos = p.blockPosition().offset(random.nextInt(5)-2, 1, random.nextInt(5)-2);
            if (!level.hasChunkAt(pos)) continue;
            Vex vex = EntityType.VEX.create(level);
            if (vex == null) continue;
            vex.moveTo(pos, 0, 0);
            vex.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.MOB_SUMMONED, null);
            vex.setOwner(p);
            vex.setBoundOrigin(pos);
            vex.setTarget(p.getTarget());
            int life = 20 * (30 + random.nextInt(90));
            vex.setLimitedLife(life);
            long expiry = level.getGameTime() + life;
            vex.addTag("eld_pirate_expiry=" + expiry);
            if (level.addFreshEntity(vex)) owned.put(vex.getUUID(), expiry);
        }
    }

    void bite(PillagerPirate p, ServerLevel level, LivingEntity target) {
        double angle = Math.atan2(target.getZ()-p.getZ(), target.getX()-p.getX());
        if (p.distanceToSqr(target) < 9) {
            for (int i = 0; i < 5; i++) fang(p, level, target, angle + i*Math.PI*2/5, 1.5, 0);
            for (int i = 0; i < 8; i++) fang(p, level, target, angle + i*Math.PI/4 + 1.25, 2.5, 3);
        } else {
            for (int i = 0; i < 16; i++) fang(p, level, target, angle, 1.25*(i+1), i);
        }
    }

    private void fang(PillagerPirate p, ServerLevel level, LivingEntity target, double angle,
                      double distance, int delay) {
        double x = p.getX() + Math.cos(angle)*distance;
        double z = p.getZ() + Math.sin(angle)*distance;
        BlockPos pos = BlockPos.containing(x, Math.max(p.getY(), target.getY()) + 1, z);
        if (!level.hasChunkAt(pos)) return;
        while (pos.getY() >= Math.floor(Math.min(p.getY(), target.getY())) - 1) {
            if (level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
                var shape = level.getBlockState(pos).getCollisionShape(level, pos);
                double y = pos.getY() + (shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y));
                level.addFreshEntity(new EvokerFangs(level, x, y, z, (float)angle, delay, p));
                return;
            }
            pos = pos.below();
        }
    }

    void save(CompoundTag tag) {
        tag.putInt("Fangs", fangs);
        tag.putInt("Summon", summon);
        CompoundTag ids = new CompoundTag();
        owned.forEach((id, expiry) -> ids.putLong(id.toString(), expiry));
        tag.put("Vexes", ids);
    }

    void load(CompoundTag tag) {
        fangs = tag.getInt("Fangs");
        summon = tag.getInt("Summon");
        fighting = 0;
        owned.clear();
        var ids = tag.getCompound("Vexes");
        for (String id : ids.getAllKeys()) {
            try {
                owned.put(UUID.fromString(id), ids.getLong(id));
            } catch (IllegalArgumentException ignored) { }
        }
    }
}
