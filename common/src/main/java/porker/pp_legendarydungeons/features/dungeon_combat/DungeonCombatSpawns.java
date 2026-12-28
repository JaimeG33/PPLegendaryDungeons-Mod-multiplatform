package porker.pp_legendarydungeons.features.dungeon_combat;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.Level;
import porker.pp_legendarydungeons.dungeon_rules.DungeonRuleManager;
import porker.pp_legendarydungeons.features.dungeon_mobs.DungeonMobManager;
import porker.pp_legendarydungeons.features.dungeon_mobs.DungeonMobPersistentData;

import java.util.Map;
import java.util.UUID;

public final class DungeonCombatSpawns {
    public static final Map<ResourceLocation, EntityType<? extends Mob>> MOB_TYPES = Map.of(
            ResourceLocation.withDefaultNamespace("iron_golem"), EntityType.IRON_GOLEM,
            ResourceLocation.withDefaultNamespace("bogged"), EntityType.BOGGED,
            ResourceLocation.withDefaultNamespace("pillager"), EntityType.PILLAGER,
            ResourceLocation.withDefaultNamespace("drowned"), EntityType.DROWNED,
            ResourceLocation.withDefaultNamespace("guardian"), EntityType.GUARDIAN);

    private DungeonCombatSpawns() {}

    public static Enrollment enrollment(ServerLevel level, BlockPos home, ResourceLocation behavior,
                                        String group, boolean marker, boolean pokemon) {
        if (!Level.isInSpawnableBounds(home)) {
            throw new IllegalArgumentException("Spawn position is outside world bounds");
        }
        String instance = DungeonRuleManager.findInstanceAt(level, home).orElse("");
        if (!group.isEmpty() && (!CombatAssignment.validGroup(group) || !instance.isEmpty())) {
            throw new IllegalArgumentException(instance.isEmpty()
                    ? "Invalid encounter group" : "Position belongs to dungeon instance " + instance + ". Omit the group.");
        }

        CombatAssignment assignment = new CombatAssignment(behavior, group,
                instance.isEmpty() && group.isEmpty() ? UUID.randomUUID() : null);
        CombatProfiles.Role role = CombatProfiles.resolve(assignment, pokemon);
        if (role == null) {
            throw new IllegalArgumentException("Unknown or incompatible combat behavior " + behavior);
        }
        if (instance.isEmpty() && (marker || role.aggression().requiresActiveDungeonInstance())) {
            throw new IllegalArgumentException("Combat behavior " + behavior + " requires a resolved dungeon zone here");
        }
        return new Enrollment(assignment, instance, role);
    }

    public static Mob spawnMob(ServerLevel level, Vec3 position, float yaw, float pitch,
                               ResourceLocation id, Enrollment enrollment) {
        EntityType<? extends Mob> type = MOB_TYPES.get(id);
        if (type == null) {
            throw new IllegalArgumentException("Unsupported dungeon mob type " + id);
        }
        Mob mob = type.create(level);
        if (mob == null) {
            return null;
        }
        mob.moveTo(position.x, position.y, position.z, yaw, pitch);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.COMMAND, null);
        CombatProfiles.Role role = enrollment.role();
        DungeonMobPersistentData data = new DungeonMobPersistentData(null, mob.blockPosition(),
                role.faction(), role.playerRelation(), enrollment.instanceId(), role.aggression(), enrollment.assignment());
        if (!level.addFreshEntity(mob)) {
            mob.discard();
            return null;
        }
        boolean registered = false;
        try {
            registered = DungeonMobManager.register(mob, data);
            return registered ? mob : null;
        } finally {
            if (!registered) {
                DungeonMobManager.unregister(mob.getUUID());
                mob.discard();
            }
        }
    }

    public record Enrollment(CombatAssignment assignment, String instanceId, CombatProfiles.Role role) {}
}
