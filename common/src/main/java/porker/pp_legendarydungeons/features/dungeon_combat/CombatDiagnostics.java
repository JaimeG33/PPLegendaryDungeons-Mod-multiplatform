package porker.pp_legendarydungeons.features.dungeon_combat;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.world.damagesource.DamageSource;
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

    static void damageAttempt(LivingEntity victim, DamageSource source) {
        if (TRACES.isEmpty() || !(victim.level() instanceof ServerLevel)) return;
        Trace trace = attackerTrace(source);
        if (trace != null) {
            trace.attempts++;
            trace.lastAttemptVictim = id(victim);
        }
    }

    static boolean tracingDamage(LivingEntity victim, DamageSource source) {
        return !TRACES.isEmpty() && (TRACES.containsKey(victim.getUUID()) || attackerTrace(source) != null);
    }

    static void damageDenied(LivingEntity victim, DamageSource source, String reason) {
        damageResult(victim, source, "veto=" + reason);
    }

    static void damageApplied(LivingEntity victim, DamageSource source, float lost, UUID responsible) {
        damageResult(victim, source, "healthLoss=" + lost
                + (responsible == null ? "" : " provokingPlayer=" + responsible));
    }

    private static void damageResult(LivingEntity victim, DamageSource source, String result) {
        if (TRACES.isEmpty()) return;
        Trace attacker = attackerTrace(source);
        Trace defender = TRACES.get(victim.getUUID());
        if (attacker != null || defender != null) {
            String details = "source=" + id(source.getEntity()) + " victim=" + id(victim) + " " + result;
            if (attacker != null) attacker.lastDamageResult = details;
            if (defender != null) defender.lastDamageResult = details;
        }
    }

    private static Trace attackerTrace(DamageSource source) {
        return source.getEntity() == null ? null : TRACES.get(source.getEntity().getUUID());
    }

    public static String inspect(Entity entity) {
        if (entity instanceof porker.pp_legendarydungeons.entities.PillagerPirate pirate) return pirate.inspectCombat();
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
                + " lastRejection=" + rejection
                + (mob instanceof PokemonEntity && assignment != null
                    ? " backend=native fightOrFlight=" + FightOrFlightEncounterPolicy.status() : "")
                + (trace == null || trace.lastDamageResult == null ? "" : " lastDamage=" + trace.lastDamageResult)
                + retaliation(mob, role, nativeCombat);
    }

    private static String retaliation(Mob mob, CombatProfiles.Role role, NativeDungeonCombat combat) {
        if (role == null || !role.playerRelation().equals("faction_retaliatory")
                || !(mob.level() instanceof ServerLevel level) || combat == null || combat.target() == null) {
            return "";
        }
        LivingEntity target = combat.target();
        long ticks = target instanceof net.minecraft.server.level.ServerPlayer
                ? CombatProvocation.remaining(level, CombatActor.of(mob), role.faction(), target.getUUID(), null)
                : CombatProvocation.remaining(level, CombatActor.of(mob), role.faction(),
                        EncounterDamage.playerOwner(level, target), target);
        return ticks > 0 ? " provocationTargetTicks=" + ticks : "";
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
        String lastDamageResult;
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
