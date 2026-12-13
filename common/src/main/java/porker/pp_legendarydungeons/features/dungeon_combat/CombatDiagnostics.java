package porker.pp_legendarydungeons.features.dungeon_combat;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.EntityEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.level.Level;
import net.minecraft.resources.ResourceKey;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.features.dungeon_factions.DungeonFactionService;
import porker.pp_legendarydungeons.features.dungeon_mobs.DungeonMobManager;
import porker.pp_legendarydungeons.features.dungeon_pokemon.DungeonPokemonManager;
import porker.pp_legendarydungeons.features.dungeon_pokemon.DungeonPokemonProfileRegistry;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public final class CombatDiagnostics {
    private static final Map<UUID, Trace> TRACES = new HashMap<>();

    private CombatDiagnostics() {}

    public static void register() {
        EntityEvent.LIVING_HURT.register((victim, source, amount) -> {
            if (!TRACES.isEmpty() && victim.level() instanceof ServerLevel
                    && source.getEntity() instanceof Mob attacker) {
                Trace trace = TRACES.get(attacker.getUUID());
                if (trace != null) {
                    trace.attempts++;
                    trace.lastAttemptVictim = id(victim);
                }
            }
            return EventResult.pass();
        });
    }

    public static String inspect(Entity entity) {
        if (!(entity instanceof Mob mob)) {
            return null;
        }
        if (entity instanceof PokemonEntity pokemon) {
            return DungeonPokemonManager.getRecord(entity.getUUID()).map(record -> {
                var profile = record.profileId() == null ? null
                        : DungeonPokemonProfileRegistry.get(record.profileId()).orElse(null);
                return describe(mob, record.combat(), record.homePosition(), record.instanceId(),
                        profile == null ? "unknown" : profile.player_relation)
                        + " pokemon=" + pokemon.getPokemon().getUuid() + " dungeonProfile=" + record.profileId()
                        + " spawnProfile=" + (record.spawnProfileId() != null ? record.spawnProfileId()
                        : profile == null ? "unknown" : profile.spawn_profile) + " " + brain(pokemon);
            }).orElse(null);
        }
        return DungeonMobManager.getRecord(entity.getUUID()).map(record ->
                describe(mob, record.data().combat(), record.data().homePosition(), record.data().instanceId(),
                        record.data().playerRelation()) + " legacyProfile=" + record.data().profileId()
                        + " type=" + mob.getType().toShortString()).orElse(null);
    }

    private static String describe(Mob mob, CombatAssignment assignment, BlockPos home, String instance, String legacyRelation) {
        var role = assignment == null ? null : CombatProfiles.resolve(assignment, mob instanceof PokemonEntity);
        Trace trace = TRACES.get(mob.getUUID());
        String encounter = !instance.isEmpty() ? "instance:" + instance
                : assignment == null ? "legacy"
                : !assignment.group().isEmpty() ? "group:" + assignment.group() : "isolated:" + assignment.isolatedId();
        String equipment = Arrays.stream(EquipmentSlot.values()).filter(slot -> !mob.getItemBySlot(slot).isEmpty())
                .map(slot -> slot.getName() + "=" + mob.getItemBySlot(slot).getHoverName().getString())
                .collect(Collectors.joining(","));
        NativeDungeonCombat nativeCombat = NativeDungeonCombat.get(mob);
        String rejection = nativeCombat != null && nativeCombat.reason() != null ? nativeCombat.reason()
                : assignment != null && role == null ? "missing or incompatible behavior"
                : trace == null ? "unobserved" : trace.lastRejection;
        return "entity=" + mob.getUUID() + " dimension=" + mob.level().dimension().location() + " home=" + home
                + " encounter=" + encounter + " behavior=" + (assignment == null ? "legacy" : assignment.behaviorId())
                + " faction=" + DungeonFactionService.factionOf(mob).map(Object::toString).orElse("none")
                + " playerRelation=" + (assignment == null ? legacyRelation : role == null ? "unresolved" : role.playerRelation())
                + " encounterCombat=" + (assignment == null ? "legacy" : nativeCombat == null ? "enrolled" : nativeCombat.status())
                + " equipment=[" + equipment + "] target=" + id(mob.getTarget()) + " intendedTarget=" + id(nativeCombat == null ? mob.getTarget() : nativeCombat.target())
                + " lastRejection=" + rejection;
    }

    public static boolean setDebug(Entity entity, boolean enabled) {
        if (inspect(entity) == null) {
            return false;
        }
        if (enabled) {
            TRACES.put(entity.getUUID(), new Trace(entity.level().dimension(), "none observed"));
        } else {
            forget(entity.getUUID());
        }
        return true;
    }

    public static void forget(UUID id) {
        TRACES.remove(id);
    }

    public static void clear() {
        TRACES.clear();
    }

    public static void decision(Mob mob, LivingEntity intended, String rejection) {
        Trace trace = TRACES.get(mob.getUUID());
        if (trace != null) {
            trace.intended = id(intended);
            if (rejection != null) {
                trace.lastRejection = rejection;
            } else if (intended != null && mob.getTarget() != intended) {
                trace.lastRejection = "target setter did not accept " + trace.intended;
            }
        }
    }

    public static void tick(MinecraftServer server, long tick) {
        if (TRACES.isEmpty()) {
            return;
        }
        var iterator = TRACES.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Trace trace = entry.getValue();
            var level = server.getLevel(trace.dimension);
            if (level == null || !(level.getEntity(entry.getKey()) instanceof Mob mob) || !mob.isAlive()) {
                iterator.remove();
                continue;
            }
            NativeDungeonCombat nativeCombat = NativeDungeonCombat.get(mob);
            LivingEntity target = mob instanceof PokemonEntity && nativeCombat != null
                    ? nativeCombat.target() : mob.getTarget();
            if (target != null && id(target).equals(trace.target) && target.getHealth() < trace.health) {
                trace.observedHealthLoss += trace.health - target.getHealth();
            }
            trace.target = id(target);
            trace.health = target == null ? 0 : target.getHealth();
            if (tick % 20 != 0) {
                continue;
            }
            String status = inspect(mob);
            if (status == null) {
                iterator.remove();
                continue;
            }
            var path = mob.getNavigation().getPath();
            LegendaryDungeons.LOGGER.info("[Dungeon Combat] tick={} {} intended={} path={} distance={} victimSampledHealthLoss={} incomingDamageAttempts={} lastAttemptVictim={} lastHurtVictim={}",
                    tick, status, trace.intended, path == null ? "none" : path.getNextNodeIndex() + "/" + path.getNodeCount(),
                    target == null ? "-" : mob.distanceTo(target), trace.observedHealthLoss,
                    trace.attempts, trace.lastAttemptVictim, id(mob.getLastHurtMob()));
            trace.attempts = 0;
            trace.observedHealthLoss = 0;
        }
    }

    private static String brain(PokemonEntity pokemon) {
        var brain = pokemon.getBrain();
        return "activity=" + brain.getActiveNonCoreActivity()
                + " attackMemory=" + (brain.checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)
                ? brain.getMemory(MemoryModuleType.ATTACK_TARGET).map(CombatDiagnostics::id).orElse("-") : "-")
                + " angerMemory=" + (brain.checkMemory(MemoryModuleType.ANGRY_AT, MemoryStatus.REGISTERED)
                ? brain.getMemory(MemoryModuleType.ANGRY_AT).map(UUID::toString).orElse("-") : "-")
                + " walkMemory=" + (brain.checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED)
                ? brain.getMemory(MemoryModuleType.WALK_TARGET)
                        .map(walk -> walk.getTarget().currentBlockPosition().toShortString()).orElse("-") : "-")
                + " battling=" + pokemon.isBattling() + " busy=" + pokemon.isBusy();
    }

    private static String id(Entity entity) {
        return entity == null ? "-" : entity.getUUID().toString();
    }

    private static final class Trace {
        final ResourceKey<Level> dimension;
        String lastRejection;
        String intended = "-";
        String target = "-";
        int attempts;
        String lastAttemptVictim = "-";
        float health;
        float observedHealthLoss;

        Trace(ResourceKey<Level> dimension, String lastRejection) {
            this.dimension = dimension;
            this.lastRejection = lastRejection;
        }
    }
}
