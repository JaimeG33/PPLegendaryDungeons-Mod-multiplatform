package porker.pp_legendarydungeons.features.dungeon_combat;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import porker.pp_legendarydungeons.dungeon_rules.DungeonRuleManager;
import porker.pp_legendarydungeons.dungeon_rules.instance.DungeonCompletionService;
import porker.pp_legendarydungeons.features.dungeon_mobs.DungeonMobManager;
import porker.pp_legendarydungeons.features.dungeon_pokemon.DungeonPokemonManager;
import porker.pp_legendarydungeons.features.dungeon_pokemon.DungeonPokemonSpawner;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** Operator-run fixtures for reproducing the Phase 5 matrix. Nothing runs on a scheduler. */
public final class DungeonCombatTestCommands {
    public static final String FIXTURE_TAG = "pp_eld_p5";
    private static final String OWNER_PREFIX = "pp_eld_p5_owner_";
    private static final String CASE_PREFIX = "pp_eld_p5_case_";
    private static final int SEARCH_RADIUS = 64;
    private static final int INSPECT_LIMIT = 10;
    private static final ResourceLocation ARIADOS = mod("dungeon_enemy/common/ariados");
    private static final ResourceLocation GASTLY = mod("dungeon_enemy/common/gastly");
    private static final ResourceLocation PIRATE = mod("pirate");
    private static final ResourceLocation DEFENDER = mod("defender");
    private static final ResourceLocation VANILLA_DEFENDER = mod("vanilla_defender");
    private static final ResourceLocation NEUTRAL = mod("neutral_defender");

    private static final MobSpec ARIADOS_PIRATE = new MobSpec(ARIADOS, PIRATE, true);
    private static final MobSpec GASTLY_DEFENDER = new MobSpec(GASTLY, DEFENDER, true);
    private static final MobSpec GASTLY_NEUTRAL = new MobSpec(GASTLY, NEUTRAL, true);
    private static final MobSpec PILLAGER = new MobSpec(ResourceLocation.withDefaultNamespace("pillager"), PIRATE, false);
    private static final MobSpec DROWNED = new MobSpec(ResourceLocation.withDefaultNamespace("drowned"), VANILLA_DEFENDER, false);
    private static final MobSpec GUARDIAN = new MobSpec(ResourceLocation.withDefaultNamespace("guardian"), VANILLA_DEFENDER, false);

    private static final Map<String, List<Placement>> SCENARIOS = Map.ofEntries(
            Map.entry("pokemon_pair", List.of(at(ARIADOS_PIRATE, 0, 0), at(GASTLY_DEFENDER, 11, 0))),
            Map.entry("pillager_pair", List.of(at(PILLAGER, 0, 0), at(GASTLY_DEFENDER, 11, 0))),
            Map.entry("drowned_pair", List.of(at(ARIADOS_PIRATE, 0, 0), water(DROWNED, 11, 0))),
            Map.entry("drowned_land", List.of(at(ARIADOS_PIRATE, 0, 0), at(DROWNED, 11, 0))),
            Map.entry("guardian_pair", List.of(at(ARIADOS_PIRATE, 0, 0), water(GUARDIAN, 11, 0))),
            Map.entry("kyogre", List.of(at(ARIADOS_PIRATE, 0, -2), at(PILLAGER, 0, 2),
                    at(GASTLY_DEFENDER, 11, -4), water(DROWNED, 11, -1), water(GUARDIAN, 11, 3))),
            Map.entry("pirate", List.of(at(ARIADOS_PIRATE, 6, 0))),
            Map.entry("defender", List.of(at(GASTLY_DEFENDER, 6, 0))),
            Map.entry("neutral_defender", List.of(at(GASTLY_NEUTRAL, 6, 0))),
            Map.entry("no_moves", List.of(at(new MobSpec(ARIADOS, mod("test/phase5_no_moves"), true), 0, 0),
                    at(GASTLY_DEFENDER, 11, 0))),
            Map.entry("leash", List.of(at(ARIADOS_PIRATE, 0, 0), at(GASTLY_DEFENDER, 15, 15))),
            Map.entry("blocked_path", List.of(at(ARIADOS_PIRATE, 0, 0), at(GASTLY_DEFENDER, 11, 0))),
            Map.entry("allies", List.of(at(ARIADOS_PIRATE, 0, 0),
                    at(new MobSpec(GASTLY, PIRATE, true), 10, 0))),
            Map.entry("adjacent_groups", List.of(at(ARIADOS_PIRATE, 0, 0),
                    at(GASTLY_DEFENDER, 10, 0).inGroup(1))),
            Map.entry("isolated", List.of(at(ARIADOS_PIRATE, 0, 0), at(GASTLY_DEFENDER, 10, 0))),
            Map.entry("dimension_pirate", List.of(at(ARIADOS_PIRATE, 6, 0))),
            Map.entry("dimension_defender", List.of(at(GASTLY_DEFENDER, 6, 0))),
            Map.entry("retaliation", List.of(at(DROWNED, 4, 0), at(GASTLY_DEFENDER, 8, 0),
                    at(GASTLY_DEFENDER, 8, -3), at(GASTLY_DEFENDER, 0, 8).inGroup(1))),
            Map.entry("friendly_fire", List.of(at(PILLAGER, 12, 0), at(PILLAGER, 6, 0).stationary())),
            Map.entry("cross_group_shot", List.of(at(PILLAGER, 12, 0),
                    at(GASTLY_DEFENDER, 6, 0).inGroup(1).stationary())),
            Map.entry("capture_allowed", List.of(at(GASTLY_DEFENDER, 6, 0))),
            Map.entry("capture_denied", List.of(at(GASTLY_DEFENDER, 6, 0).withProfile(mod("test/phase5_uncatchable")))),
            Map.entry("loot_additional", List.of(at(GASTLY_DEFENDER, 6, 0)
                    .withProfile(mod("test/phase5_loot_additional")))),
            Map.entry("loot_replace", List.of(at(GASTLY_DEFENDER, 6, 0)
                    .withProfile(mod("test/phase5_loot_replace")))),
            Map.entry("death_effect", List.of(at(ARIADOS_PIRATE, 0, 0),
                    at(new MobSpec(mod("dungeon_enemy/advanced/ceruledge"), DEFENDER, true), 11, 0)
                            .withProfile(mod("example/advanced/ceruledge")))),
            Map.entry("persistence", List.of(at(PILLAGER, 5, -3), at(ARIADOS_PIRATE, 5, 3))),
            Map.entry("instance_pair", List.of(
                    at(new MobSpec(ARIADOS, mod("test/phase5_active_pirate"), true), 0, 0),
                    at(new MobSpec(GASTLY, mod("test/phase5_active_defender"), true), 11, 0)))
    );

    private DungeonCombatTestCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> commands() {
        return literal("test")
                .then(literal("setup").then(argument("scenario", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(SCENARIOS.keySet(), builder))
                        .executes(context -> setup(context.getSource(), StringArgumentType.getString(context, "scenario")))))
                .then(literal("inspect").executes(context -> inspect(context.getSource())))
                .then(literal("debug")
                        .then(literal("on").executes(context -> debug(context.getSource(), true)))
                        .then(literal("off").executes(context -> debug(context.getSource(), false))))
                .then(literal("clear").executes(context -> clear(context.getSource())))
                .then(literal("leash")
                        .then(literal("acquire").executes(context -> leash(context.getSource(), 11, false)))
                        .then(literal("retain").executes(context -> leash(context.getSource(), 24, false)))
                        .then(literal("break").executes(context -> leash(context.getSource(), 32, false)))
                        .then(literal("return").executes(context -> leash(context.getSource(), 32, true))))
                .then(literal("stress")
                        .then(stressCommand("idle", false))
                        .then(stressCommand("engaged", true)))
                .then(literal("instance")
                        .then(literal("complete").executes(context -> instance(context.getSource(), true)))
                        .then(literal("reactivate").executes(context -> instance(context.getSource(), false))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> stressCommand(String name, boolean engaged) {
        return literal(name).then(argument("count", IntegerArgumentType.integer(1, 80))
                .executes(context -> stress(context.getSource(), IntegerArgumentType.getInteger(context, "count"), engaged)));
    }

    private static int setup(CommandSourceStack source, String scenario) throws CommandSyntaxException {
        var placements = SCENARIOS.get(scenario);
        if (placements == null) return fail(source, "Unknown Phase 5 scenario " + scenario);
        return spawn(source, scenario, placements);
    }

    private static int stress(CommandSourceStack source, int count, boolean engaged) throws CommandSyntaxException {
        List<Placement> placements = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            MobSpec spec = index % 2 == 0 ? ARIADOS_PIRATE : GASTLY_DEFENDER;
            placements.add(at(spec, 4 + (index % 8) * 3, (index / 8) * 3 - 12)
                    .inGroup(engaged ? 0 : index));
        }
        return spawn(source, engaged ? "stress_engaged" : "stress_idle", placements);
    }

    private static int spawn(CommandSourceStack source, String scenario, List<Placement> placements)
            throws CommandSyntaxException {
        String owner = ownerTag(source);
        ServerLevel level = source.getLevel();
        if (!nearby(source, CASE_PREFIX + scenario).isEmpty()) {
            return fail(source, "This scenario already has nearby fixtures. Use /eld test clear first.");
        }
        boolean instance = scenario.equals("instance_pair");
        boolean sharedDimensions = scenario.startsWith("dimension_");
        boolean isolated = scenario.equals("isolated");
        String run = "p5_" + (sharedDimensions ? source.getPlayerOrException().getUUID() : UUID.randomUUID());
        List<Prepared> prepared = new ArrayList<>(placements.size());
        List<Mob> spawned = new ArrayList<>(placements.size());
        try {
            String expectedInstance = null;
            for (Placement placement : placements) {
                Vec3 position = source.getPosition().add(placement.x(), 0, placement.z());
                BlockPos block = BlockPos.containing(position);
                if (!level.hasChunkAt(block)) {
                    throw new IllegalArgumentException("Fixture position is outside loaded chunks: " + block.toShortString());
                }
                if (placement.water()) {
                    BlockPos water = waterAtOrBelow(level, block);
                    if (water == null) {
                        throw new IllegalArgumentException("Water needed at or within two blocks below "
                                + block.toShortString() + ". Aquatic fixtures are east of your command position.");
                    }
                    position = Vec3.atBottomCenterOf(water);
                    block = water;
                }
                if (!instance && DungeonRuleManager.findInstanceAt(level, block).isPresent()) {
                    throw new IllegalArgumentException("Use an arena outside active dungeon zones for this scenario");
                }
                String group = instance || isolated ? "" : run + "_" + placement.group();
                MobSpec spec = placement.spec();
                var enrollment = DungeonCombatSpawns.enrollment(level, block, spec.behavior(), group,
                        false, spec.pokemon());
                if (instance) {
                    if (expectedInstance == null) expectedInstance = enrollment.instanceId();
                    if (!expectedInstance.equals(enrollment.instanceId())) {
                        throw new IllegalArgumentException("Both instance fixtures must be within the same resolved zone");
                    }
                }
                prepared.add(new Prepared(placement, position, enrollment));
            }
            for (Prepared entry : prepared) {
                Placement placement = entry.placement();
                MobSpec spec = placement.spec();
                Mob mob;
                if (spec.pokemon()) {
                    mob = DungeonPokemonSpawner.spawn(level, entry.position(), 0, 0,
                            spec.id(), placement.profile(), entry.enrollment());
                } else {
                    mob = DungeonCombatSpawns.spawnMob(level, entry.position(), 0, 0, spec.id(), entry.enrollment());
                }
                if (mob == null) throw new IllegalArgumentException("Could not spawn fixture " + spec.id());
                spawned.add(mob);
                mob.addTag(FIXTURE_TAG);
                mob.addTag(owner);
                mob.addTag(CASE_PREFIX + scenario);
                if (placement.noAi()) mob.setNoAi(true);
            }
        } catch (RuntimeException exception) {
            spawned.forEach(DungeonCombatTestCommands::removeFixture);
            return fail(source, "Fixture setup failed: " + exception.getMessage());
        }
        source.sendSuccess(() -> Component.literal("Phase 5 " + scenario + " spawned " + spawned.size()
                + " actors. /eld test inspect shows nearby fixtures."), false);
        if (!scenario.startsWith("stress_")) show(source, spawned);
        return spawned.size();
    }

    private static int inspect(CommandSourceStack source) throws CommandSyntaxException {
        List<Mob> fixtures = nearby(source, null);
        if (fixtures.isEmpty()) return fail(source, "No nearby Phase 5 fixtures from this player");
        source.sendSuccess(() -> Component.literal("Phase 5 nearby fixtures: " + fixtures.size()), false);
        show(source, fixtures);
        return fixtures.size();
    }

    private static void show(CommandSourceStack source, List<Mob> fixtures) {
        for (Mob mob : fixtures.stream().limit(INSPECT_LIMIT).toList()) {
            String description = CombatDiagnostics.inspect(mob);
            if (description != null) source.sendSuccess(
                    () -> Component.literal(mob.getName().getString() + " HP=" + mob.getHealth()
                            + "/" + mob.getMaxHealth() + " " + description), false);
        }
    }

    private static int debug(CommandSourceStack source, boolean enabled) throws CommandSyntaxException {
        int changed = 0;
        for (Mob mob : nearby(source, null)) {
            // Disable all nearby traces, but avoid turning a stress run into a logging benchmark.
            if (enabled && changed >= INSPECT_LIMIT) break;
            if (CombatDiagnostics.setDebug(mob, enabled)) changed++;
        }
        int count = changed;
        source.sendSuccess(() -> Component.literal("Phase 5 debug " + (enabled ? "on" : "off")
                + " for " + count + " actors"), false);
        return changed;
    }

    private static int clear(CommandSourceStack source) throws CommandSyntaxException {
        List<Mob> fixtures = nearby(source, null);
        fixtures.forEach(DungeonCombatTestCommands::removeFixture);
        source.sendSuccess(() -> Component.literal("Removed " + fixtures.size() + " nearby Phase 5 fixtures"), false);
        return fixtures.size();
    }

    private static void removeFixture(Mob mob) {
        NativeDungeonCombat.detach(mob);
        if (mob instanceof PokemonEntity) DungeonPokemonManager.unregister(mob.getUUID());
        else DungeonMobManager.unregister(mob.getUUID());
        mob.discard();
    }

    private static int leash(CommandSourceStack source, int distance, boolean checkReturn) throws CommandSyntaxException {
        List<Mob> pair = nearby(source, CASE_PREFIX + "leash");
        Mob pirate = null;
        Mob defender = null;
        for (Mob mob : pair) {
            CombatActor actor = CombatActor.of(mob);
            if (actor == null) continue;
            if (PIRATE.equals(actor.assignment().behaviorId())) pirate = mob;
            if (DEFENDER.equals(actor.assignment().behaviorId())) defender = mob;
        }
        if (pirate == null || defender == null) return fail(source, "Set up a live pair with /eld test setup leash first");
        Vec3 home = Vec3.atBottomCenterOf(CombatActor.of(pirate).home());
        defender.teleportTo(home.x + distance, home.y, home.z);
        if (checkReturn) pirate.teleportTo(home.x, home.y, home.z + 18);
        source.sendSuccess(() -> Component.literal("Moved leash fixtures. Give them a moment, then /eld test inspect."), false);
        return 1;
    }

    private static int instance(CommandSourceStack source, boolean complete) throws CommandSyntaxException {
        var actors = nearby(source, CASE_PREFIX + "instance_pair");
        String instance = null;
        for (Mob mob : actors) {
            CombatActor actor = CombatActor.of(mob);
            if (actor == null || actor.instance().isEmpty()) continue;
            if (instance != null && !instance.equals(actor.instance())) {
                return fail(source, "More than one test instance is nearby. Move closer to an isolated fixture pair.");
            }
            instance = actor.instance();
        }
        if (instance == null) return fail(source, "No nearby instance_pair fixture");
        boolean changed = complete
                ? DungeonCompletionService.completeInstance(source.getServer(), instance)
                : DungeonCompletionService.reactivateInstance(source.getServer(), instance);
        if (!changed) return fail(source, "The fixture instance state did not change");
        String message = "Phase 5 fixture instance " + instance + (complete ? " completed" : " reactivated");
        source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }

    private static List<Mob> nearby(CommandSourceStack source, String scenarioTag) throws CommandSyntaxException {
        String owner = ownerTag(source);
        Vec3 origin = source.getPosition();
        return source.getLevel().getEntitiesOfClass(Mob.class, new AABB(origin, origin).inflate(SEARCH_RADIUS),
                        mob -> mob.isAlive() && mob.distanceToSqr(origin) <= SEARCH_RADIUS * SEARCH_RADIUS
                                && mob.getTags().contains(FIXTURE_TAG) && mob.getTags().contains(owner)
                                && (scenarioTag == null || mob.getTags().contains(scenarioTag))
                                && !isOwnedPokemon(mob))
                .stream().sorted(Comparator.comparingDouble(mob -> mob.distanceToSqr(origin))).toList();
    }

    private static boolean isOwnedPokemon(Mob mob) {
        if (!(mob instanceof PokemonEntity pokemon)) return false;
        return pokemon.getOwnerUUID() != null || pokemon.getPokemon().isPlayerOwned();
    }

    private static String ownerTag(CommandSourceStack source) throws CommandSyntaxException {
        return OWNER_PREFIX + source.getPlayerOrException().getUUID();
    }

    private static int fail(CommandSourceStack source, String message) {
        source.sendFailure(Component.literal(message));
        return 0;
    }

    private static BlockPos waterAtOrBelow(ServerLevel level, BlockPos position) {
        for (int offset = 0; offset <= 2; offset++) {
            BlockPos candidate = position.below(offset);
            if (level.getFluidState(candidate).is(FluidTags.WATER)) return candidate;
        }
        return null;
    }

    private static ResourceLocation mod(String id) {
        return DungeonCombatCommands.modId(id);
    }

    private static Placement at(MobSpec spec, int x, int z) {
        return new Placement(spec, x, z, 0, false, false, null);
    }

    private static Placement water(MobSpec spec, int x, int z) {
        return new Placement(spec, x, z, 0, true, false, null);
    }

    private record MobSpec(ResourceLocation id, ResourceLocation behavior, boolean pokemon) {}

    private record Placement(MobSpec spec, int x, int z, int group, boolean water, boolean noAi,
                             ResourceLocation profile) {
        Placement inGroup(int value) {
            return new Placement(spec, x, z, value, water, noAi, profile);
        }

        Placement stationary() {
            return new Placement(spec, x, z, group, water, true, profile);
        }

        Placement withProfile(ResourceLocation value) {
            return new Placement(spec, x, z, group, water, noAi, value);
        }
    }

    private record Prepared(Placement placement, Vec3 position, DungeonCombatSpawns.Enrollment enrollment) {}
}
