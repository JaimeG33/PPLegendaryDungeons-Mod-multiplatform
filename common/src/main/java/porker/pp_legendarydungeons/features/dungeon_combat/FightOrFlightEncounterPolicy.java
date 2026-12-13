package porker.pp_legendarydungeons.features.dungeon_combat;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import porker.pp_legendarydungeons.compat.fightorflight.FightOrFlightMixinPlugin;
import porker.pp_legendarydungeons.features.dungeon_factions.DungeonFactionService;

/** The enrolled, unowned Pokémon remains under dungeon combat control. */
public final class FightOrFlightEncounterPolicy {
    private FightOrFlightEncounterPolicy() {}

    public static boolean ownsCombat(Entity entity) {
        return entity instanceof PokemonEntity pokemon && pokemon.level() instanceof ServerLevel
                && pokemon.getOwnerUUID() == null && !pokemon.getPokemon().isPlayerOwned()
                && DungeonFactionService.isEnrolled(pokemon);
    }

    public static String status() {
        return FightOrFlightMixinPlugin.status();
    }
}
