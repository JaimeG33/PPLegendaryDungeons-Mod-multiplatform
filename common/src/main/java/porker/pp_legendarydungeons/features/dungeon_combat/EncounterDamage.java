package porker.pp_legendarydungeons.features.dungeon_combat;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.EntityEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.projectile.Projectile;

import java.util.Objects;
import java.util.UUID;

/** Incoming protection and confirmed health loss use separate hooks. */
public final class EncounterDamage {
    private static final int PROJECTILE_LIFETIME = 200;

    private EncounterDamage() {}

    public static void register() {
        EntityEvent.LIVING_HURT.register((victim, source, amount) -> {
            CombatDiagnostics.damageAttempt(victim, source);
            if (!(victim.level() instanceof ServerLevel level)) return EventResult.pass();
            String rejection = rejection(level, victim, source);
            if (rejection == null) return EventResult.pass();
            CombatDiagnostics.damageDenied(victim, source, rejection);
            return EventResult.interruptFalse();
        });
        EntityEvent.ADD.register((entity, level) -> {
            if (level instanceof ServerLevel serverLevel && entity instanceof Projectile projectile) {
                captureProjectile(serverLevel, projectile);
            }
            return EventResult.pass();
        });
    }

    private static void captureProjectile(ServerLevel level, Projectile projectile) {
        if (projectile.getTags().contains(EncounterProjectile.ORIGIN_TAG)
                || !(projectile.getOwner() instanceof Mob shooter)) return;
        CombatActor actor = CombatActor.of(shooter);
        if (actor == null) return;

        projectile.addTag(EncounterProjectile.ORIGIN_TAG);
        CombatProfiles.Role role = CombatProfiles.resolve(actor.assignment(), shooter instanceof PokemonEntity);
        if (role == null) return;
        var combat = NativeDungeonCombat.get(shooter);
        LivingEntity intended = shooter.getTarget();
        if (intended == null && combat != null) intended = combat.target();
        ((EncounterProjectile) projectile).ppLegendaryDungeons$setEncounterOrigin(
                new EncounterProjectile.Origin(level.dimension(), shooter.getUUID(), actor.assignment(),
                        actor.instance(), role.faction(), intended == null ? null : intended.getUUID(),
                        level.getGameTime() + PROJECTILE_LIFETIME));
    }

    private static String rejection(ServerLevel level, LivingEntity victim, DamageSource source) {
        Entity causing = source.getEntity();
        EncounterProjectile.Origin origin = null;
        if (source.getDirectEntity() instanceof Projectile projectile) {
            var tracking = (EncounterProjectile) projectile;
            origin = tracking.ppLegendaryDungeons$getEncounterOrigin();
            if (origin != null && level.getGameTime() >= origin.expiresAt()) {
                tracking.ppLegendaryDungeons$setEncounterOrigin(null);
                return "encounter projectile expired";
            }
            if (origin == null && projectile.getTags().contains(EncounterProjectile.ORIGIN_TAG)) {
                return "encounter projectile has no active launch";
            }
            if (origin != null) {
                if (!origin.dimension().equals(level.dimension())) return "projectile left encounter dimension";
                if (causing != null && !causing.getUUID().equals(origin.shooter())) return "projectile shooter changed";
                causing = level.getEntity(origin.shooter());
                if (!(causing instanceof Mob)) return "projectile shooter unavailable";
            } else if (causing == null) {
                causing = projectile.getOwner();
            }
        }
        if (!(causing instanceof Mob shooter)) return null;
        CombatActor actor = CombatActor.of(shooter);
        if (actor == null) return origin == null ? null : "projectile shooter no longer enrolled";

        var role = CombatProfiles.resolve(actor.assignment(), shooter instanceof PokemonEntity);
        if (origin != null && (role == null || !actor.assignment().equals(origin.assignment())
                || !actor.instance().equals(origin.instance()) || !role.faction().equals(origin.faction()))) {
            return "projectile shooter changed encounter role";
        }
        String suspended = CombatEligibility.suspension(shooter, actor, role);
        if (suspended != null) return suspended;

        boolean nativePlayerTarget = origin == null ? shooter.getTarget() == victim
                : victim.getUUID().equals(origin.intended());
        return CombatEligibility.impactRejection(shooter, actor, role, victim, nativePlayerTarget);
    }

    public static Outcome beforeHealthWrite(LivingEntity victim, DamageSource source) {
        if (!(victim.level() instanceof ServerLevel level)) return null;
        CombatActor actor = CombatActor.of(victim);
        CombatProfiles.Role role = actor == null ? null
                : CombatProfiles.resolve(actor.assignment(), victim instanceof PokemonEntity);
        Responsibility responsibility = role == null ? null : responsible(level, source);
        if (responsibility == null && !CombatDiagnostics.tracingDamage(victim, source)) return null;
        return new Outcome(level, victim, source, victim.getHealth(), actor, role, responsibility);
    }

    public static void afterHealthWrite(Outcome outcome, float healthAfter) {
        float lost = outcome.healthBefore() - healthAfter;
        if (!Float.isFinite(lost) || lost <= 0) return;

        Responsibility responsible = outcome.responsibility();
        if (responsible != null) {
            porker.pp_legendarydungeons.world_events.EventGroups.credit(outcome.level(),outcome.victim(),responsible.player());
            CombatProvocation.record(outcome.level(), outcome.actor(), outcome.role(),
                    responsible.player(), responsible.companion());
        }
        CombatDiagnostics.damageApplied(outcome.victim(), outcome.source(), lost,
                responsible == null ? null : responsible.player());
    }

    private static Responsibility responsible(ServerLevel level, DamageSource source) {
        Entity causing = source.getEntity();
        Entity direct = source.getDirectEntity();
        if (direct instanceof Projectile projectile) {
            Entity shooter = projectile.getOwner();
            if (causing != null && shooter != null && !causing.getUUID().equals(shooter.getUUID())) return null;
            causing = causing == null ? shooter : causing;
        } else if (direct != causing) {
            return null;
        }
        if (causing instanceof ServerPlayer player) {
            return new Responsibility(player.getUUID(), null);
        }
        if (!(causing instanceof LivingEntity companion) || CombatActor.of(companion) != null) return null;
        UUID owner = playerOwner(level, companion);
        return owner == null ? null : new Responsibility(owner, companion);
    }

    static UUID playerOwner(ServerLevel level, LivingEntity companion) {
        if (companion instanceof PokemonEntity pokemon) {
            if (!pokemon.getPokemon().isPlayerOwned()) return null;
            UUID owner = pokemon.getPokemon().getOwnerUUID();
            UUID entityOwner = pokemon.getOwnerUUID();
            return entityOwner == null || Objects.equals(owner, entityOwner) ? owner : null;
        }
        if (!(companion instanceof OwnableEntity owned)) return null;
        UUID owner = owned.getOwnerUUID();
        if (owner == null) return null;
        if (companion instanceof TamableAnimal || owned.getOwner() instanceof ServerPlayer
                || level.getServer().getPlayerList().getPlayer(owner) != null) {
            return owner;
        }
        return null;
    }

    private record Responsibility(UUID player, LivingEntity companion) {}

    public record Outcome(ServerLevel level, LivingEntity victim, DamageSource source, float healthBefore,
                          CombatActor actor, CombatProfiles.Role role, Responsibility responsibility) {}
}
