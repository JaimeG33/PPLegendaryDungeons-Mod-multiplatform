package porker.pp_legendarydungeons.mixin.compat.fightorflight;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Desc;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.features.dungeon_combat.FightOrFlightEncounterPolicy;

@Pseudo
@Mixin(targets = "me.rufia.fightorflight.utils.PokemonUtils", remap = false)
abstract class FightOrFlightCombatMixin {
    @Inject(method = {"shouldFightTarget", "shouldAvoid"}, at = @At("HEAD"),
            cancellable = true, require = 2)
    private static void ppLegendaryDungeons$preventIndependentCombat(PokemonEntity pokemon,
                                                                     CallbackInfoReturnable<Boolean> callback) {
        if (FightOrFlightEncounterPolicy.ownsCombat(pokemon)) callback.setReturnValue(false);
    }

    @Inject(method = "pokemonTryForceEncounter", at = @At("HEAD"), cancellable = true, require = 1)
    private static void ppLegendaryDungeons$preventAutomaticEncounter(PokemonEntity attacker, Entity victim,
                                                                      CallbackInfoReturnable<Boolean> callback) {
        if (FightOrFlightEncounterPolicy.ownsCombat(attacker) || FightOrFlightEncounterPolicy.ownsCombat(victim)) {
            callback.setReturnValue(false);
        }
    }

    // Name-only selectors select one overload. Typed descriptors also follow loader remapping.
    @Inject(target = @Desc(value = "pokemonForceEncounterPvE", args = {ServerPlayer.class, PokemonEntity.class},
            ret = boolean.class), at = @At("HEAD"), cancellable = true, require = 1)
    private static void ppLegendaryDungeons$preventPlayerWildEncounter(ServerPlayer player, PokemonEntity wild,
                                                                       CallbackInfoReturnable<Boolean> callback) {
        if (FightOrFlightEncounterPolicy.ownsCombat(wild)) callback.setReturnValue(false);
    }

    @Inject(target = @Desc(value = "pokemonForceEncounterPvE", args = {PokemonEntity.class, PokemonEntity.class},
            ret = boolean.class), at = @At("HEAD"), cancellable = true, require = 1)
    private static void ppLegendaryDungeons$preventPokemonWildEncounter(PokemonEntity challenger, PokemonEntity wild,
                                                                        CallbackInfoReturnable<Boolean> callback) {
        if (FightOrFlightEncounterPolicy.ownsCombat(wild)) callback.setReturnValue(false);
    }
}
