package porker.pp_legendarydungeons.features.dungeon_pokemon;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import porker.pp_legendarydungeons.dungeon_rules.DungeonRuleManager;
import porker.pp_legendarydungeons.features.dungeon_combat.DungeonCombatSpawns.Enrollment;
import porker.pp_legendarydungeons.pokemon.spawn.PokemonSpawnProfileRegistry;
import porker.pp_legendarydungeons.pokemon.spawn.PokemonSpawnService;

public final class DungeonPokemonSpawner {
    private DungeonPokemonSpawner() {}

    // Share the vanilla spawner's return type so Architectury can merge caller frames
    // without loading PokemonEntity before NeoForge applies access changes.
    public static Mob spawn(ServerLevel level, Vec3 position, float yaw, float pitch,
                            ResourceLocation generationId, ResourceLocation dungeonId, Enrollment enrollment) {
        return spawnChecked(level,position,yaw,pitch,generationId,dungeonId,enrollment,mob -> true);
    }

    public static Mob spawnChecked(ServerLevel level, Vec3 position, float yaw, float pitch,
                            ResourceLocation generationId, ResourceLocation dungeonId, Enrollment enrollment,
                            java.util.function.Predicate<Mob> prepare) {
        DungeonPokemonProfileJson profile = null;
        if (dungeonId != null) {
            profile = DungeonPokemonProfileRegistry.get(dungeonId).orElseThrow(
                    () -> new IllegalArgumentException("Unknown dungeon Pokémon profile " + dungeonId));
            generationId = ResourceLocation.parse(profile.spawn_profile);
        }
        if (generationId == null || PokemonSpawnProfileRegistry.get(generationId).isEmpty()) {
            throw new IllegalArgumentException("Unknown Pokémon spawn profile " + generationId);
        }

        String properties = profile != null && profile.capture != null && !profile.capture.allowed
                ? "uncatchable=true" : "";
        var request = new porker.pp_legendarydungeons.pokemon.spawn.PokemonSpawnRequest(
                level,generationId,position,yaw,pitch);
        PokemonEntity pokemon = PokemonSpawnService.spawnIf(request,properties,prepare::test)
                .map(result -> result.entity()).orElse(null);
        if (pokemon == null) return null;
        BlockPos home = pokemon.blockPosition();
        String instance = enrollment == null ? DungeonRuleManager.findInstanceAt(level, home).orElse("")
                : enrollment.instanceId();

        boolean registered = false;
        try {
            if (profile != null) {
                DungeonPokemonSpawnOptions.apply(level, pokemon, dungeonId, profile);
            }
            DungeonPokemonManager.register(pokemon, dungeonId, home, instance, generationId,
                    enrollment == null ? null : enrollment.assignment());
            registered = true;
            return pokemon;
        } finally {
            if (!registered) {
                DungeonPokemonManager.unregister(pokemon.getUUID());
                pokemon.discard();
            }
        }
    }
}
