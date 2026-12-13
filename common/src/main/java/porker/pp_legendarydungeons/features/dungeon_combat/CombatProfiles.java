package porker.pp_legendarydungeons.features.dungeon_combat;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import porker.pp_legendarydungeons.features.dungeon_factions.DungeonFactionProfileRegistry;
import porker.pp_legendarydungeons.features.dungeon_mobs.DungeonMobPersistentData.Aggression;

import java.util.List;
import java.util.Map;
import java.util.Set;

public final class CombatProfiles {
    private static final Set<String> RELATIONS = Set.of("hostile", "neutral", "faction_retaliatory", "vanilla");
    private static Map<ResourceLocation, Role> roles = Map.of();

    private CombatProfiles() {}

    public static Map<ResourceLocation, Role> all() {
        return roles;
    }

    public static Role resolve(CombatAssignment assignment, boolean pokemon) {
        Role role = roles.get(assignment.behaviorId());
        return role != null && (!pokemon || !role.playerRelation().equals("vanilla")) ? role : null;
    }

    public static void replaceAll(Map<ResourceLocation, Role> loaded) {
        roles = Map.copyOf(loaded);
    }

    public record Role(ResourceLocation faction, String playerRelation, Aggression aggression,
                       List<Selector> targets, int retaliationTicks, boolean allowMoves, boolean friendlyFire) {}

    public record Selector(String type, String value, TagKey<EntityType<?>> entityTypeTag) {}

    public static final class Definition {
        String faction;
        String player_relation;
        Limits aggression = new Limits();
        Options combat = new Options();
        List<Rule> targets = List.of();

        public Role compile() {
            ResourceLocation factionId = faction == null ? null : ResourceLocation.tryParse(faction);
            if (factionId == null || DungeonFactionProfileRegistry.get(factionId).isEmpty()) {
                throw new IllegalArgumentException("faction must reference a loaded faction");
            }
            if (player_relation == null || !RELATIONS.contains(player_relation)) {
                throw new IllegalArgumentException("invalid player_relation");
            }
            if (aggression == null || combat == null || targets == null) {
                throw new IllegalArgumentException("aggression, combat and targets cannot be null");
            }
            if (combat.retaliation_duration_ticks < 1 || combat.retaliation_duration_ticks > 72000) {
                throw new IllegalArgumentException("combat.retaliation_duration_ticks must be 1–72000");
            }
            return new Role(factionId, player_relation, aggression.compile(), targets.stream().map(rule -> {
                if (rule == null || rule.type == null || rule.value == null || rule.value.isBlank()) {
                    throw new IllegalArgumentException("targets entries need a type and value");
                }
                String value = rule.value.trim();
                return switch (rule.type) {
                    case "entity_tag", "scoreboard_team" -> new Selector(rule.type, value, null);
                    case "entity_type_tag" -> {
                        ResourceLocation id = ResourceLocation.tryParse(value);
                        if (id == null) throw new IllegalArgumentException("invalid targets entity_type_tag ID");
                        yield new Selector(rule.type, value, TagKey.create(Registries.ENTITY_TYPE, id));
                    }
                    default -> throw new IllegalArgumentException("unsupported targets type " + rule.type);
                };
            }).toList(), combat.retaliation_duration_ticks, combat.allow_fight_or_flight_moves, combat.friendly_fire);
        }
    }

    private static final class Rule {
        String type;
        String value;
    }

    private static final class Options {
        int retaliation_duration_ticks = 1200;
        boolean allow_fight_or_flight_moves = true;
        boolean friendly_fire = false;
    }

    private static final class Limits {
        boolean enabled = true;
        boolean exclude_creative = true;
        boolean exclude_spectators = true;
        boolean requires_active_dungeon_instance = false;
        double detection_range = 20;
        double chase_range = 28;
        double home_radius = 16;
        double return_speed = 1;
        int update_interval_ticks = 10;

        Aggression compile() {
            check("detection_range", detection_range, 0, 96);
            check("chase_range", chase_range, 0, 192);
            check("home_radius", home_radius, 0, 192);
            check("return_speed", return_speed, 0.1, 3);
            check("update_interval_ticks", update_interval_ticks, 5, 100);
            return new Aggression(enabled, exclude_creative, exclude_spectators, requires_active_dungeon_instance,
                    detection_range, chase_range, home_radius, return_speed, update_interval_ticks);
        }

        private static void check(String field, double value, double min, double max) {
            if (!Double.isFinite(value) || value < min || value > max) {
                throw new IllegalArgumentException("aggression." + field + " must be finite and within " + min + "–" + max);
            }
        }
    }
}
