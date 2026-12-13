package porker.pp_legendarydungeons.features.dungeon_combat;

import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.phys.Vec3;
import porker.pp_legendarydungeons.dungeon_rules.instance.DungeonRuleSavedData;
import porker.pp_legendarydungeons.features.dungeon_factions.DungeonFactionService;

final class CombatEligibility {
    private CombatEligibility() {}

    static String suspension(Mob mob, CombatActor actor, CombatProfiles.Role role) {
        if (role == null) return "missing or incompatible role";
        if (!(mob.level() instanceof ServerLevel level) || !mob.isAlive() || mob.isNoAi()) return "unavailable";
        if (level.getDifficulty() == Difficulty.PEACEFUL) return "peaceful difficulty";
        if (!role.aggression().enabled()) return "aggression disabled";
        if (unavailable(mob) || isOwnedPokemon(mob)) {
            return "battle, ownership or Cobblemon transition";
        }
        if (role.aggression().requiresActiveDungeonInstance() && (actor.instance().isEmpty()
                || !DungeonRuleSavedData.get(level.getServer()).get(actor.instance())
                        .map(instance -> instance.rulesAreActive()).orElse(false))) {
            return "required instance inactive";
        }
        return null;
    }

    static String rejection(Mob mob, CombatActor actor, CombatProfiles.Role role, LivingEntity victim,
                            boolean acquiring, boolean nativePlayerTarget) {
        return rejection(mob, actor, role, victim, acquiring, nativePlayerTarget, false);
    }

    static String impactRejection(Mob mob, CombatActor actor, CombatProfiles.Role role, LivingEntity victim,
                                  boolean nativePlayerTarget) {
        return rejection(mob, actor, role, victim, false, nativePlayerTarget, true);
    }

    private static String rejection(Mob mob, CombatActor actor, CombatProfiles.Role role, LivingEntity victim,
                                    boolean acquiring, boolean nativePlayerTarget, boolean impact) {
        if (victim == mob || victim.level() != mob.level() || !victim.isAlive() || victim.isRemoved()) {
            return "invalid or unavailable victim";
        }
        double range = role.aggression().chaseRange();
        Vec3 home = Vec3.atCenterOf(actor.home());
        if (range <= 0 || mob.distanceToSqr(home) > range * range || victim.distanceToSqr(home) > range * range) {
            return "outside chase leash";
        }
        double detection = role.aggression().detectionRange();
        if (acquiring && (detection <= 0 || mob.distanceToSqr(victim) > detection * detection)) {
            return "outside detection range";
        }
        if (unavailable(victim)) return "victim busy";
        ServerLevel level = (ServerLevel) mob.level();
        String relation = role.playerRelation();
        if (victim instanceof ServerPlayer player) {
            if ((role.aggression().excludeCreative() && player.isCreative())
                    || (role.aggression().excludeSpectators() && player.isSpectator())) return "excluded game mode";
            return relation.equals("hostile") || (nativePlayerTarget && relation.equals("vanilla"))
                    || (relation.equals("faction_retaliatory")
                        && CombatProvocation.remaining(level, actor, role.faction(), player.getUUID(), null) > 0)
                    ? null : "player relation";
        }

        CombatActor other = CombatActor.of(victim);
        if (other != null) {
            if (!actor.sharesEncounter(other)) return "different encounter";
            var otherRole = CombatProfiles.resolve(other.assignment(), victim instanceof PokemonEntity);
            if (otherRole == null) return "victim role unresolved";
            if (role.faction().equals(otherRole.faction())) {
                return impact && role.friendlyFire() ? null : "same faction";
            }
            if (DungeonFactionService.isHostileTo(role.faction(), victim)) return null;
        } else if (DungeonFactionService.factionOf(victim).isPresent()) {
            return "legacy encounter member";
        }

        if (isOwnedCompanion(victim)) {
            return relation.equals("faction_retaliatory") && CombatProvocation.remaining(level, actor, role.faction(),
                    EncounterDamage.playerOwner(level, victim), victim) > 0 ? null : "protected companion";
        }

        for (var selector : role.targets()) {
            boolean matches = switch (selector.type()) {
                case "entity_tag" -> victim.getTags().contains(selector.value());
                case "scoreboard_team" -> victim.getTeam() != null && victim.getTeam().getName().equals(selector.value());
                case "entity_type_tag" -> victim.getType().is(selector.entityTypeTag());
                default -> false;
            };
            if (matches) return null;
        }
        return "no hostile faction or selector";
    }

    // Keep the Cobblemon cast out of branches that also carry Minecraft locals.
    // Architectury recomputes frames before NeoForge applies Cobblemon's access transformer.
    private static boolean isOwnedPokemon(LivingEntity entity) {
        if (!(entity instanceof PokemonEntity pokemon)) return false;
        return pokemon.getPokemon().isPlayerOwned() || pokemon.getOwnerUUID() != null;
    }

    private static boolean isOwnedCompanion(LivingEntity entity) {
        return isOwnedPokemon(entity) || (entity instanceof OwnableEntity owned && owned.getOwnerUUID() != null);
    }

    private static boolean unavailable(LivingEntity entity) {
        if (entity instanceof PokemonEntity pokemon) {
            return pokemon.isBattling() || pokemon.isBusy() || pokemon.getBeamMode() != 0
                    || pokemon.isBattleClone();
        }
        if (entity instanceof ServerPlayer player) {
            return BattleRegistry.INSTANCE.getBattleByParticipatingPlayer(player) != null;
        }
        return false;
    }
}
