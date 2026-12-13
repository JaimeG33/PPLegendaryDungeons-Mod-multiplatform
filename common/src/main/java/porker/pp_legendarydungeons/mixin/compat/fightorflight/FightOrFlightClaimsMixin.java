package porker.pp_legendarydungeons.mixin.compat.fightorflight;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.features.dungeon_combat.FightOrFlightEncounterPolicy;

@Pseudo
@Mixin(targets = "me.rufia.fightorflight.utils.FOFTargetClaims", remap = false)
abstract class FightOrFlightClaimsMixin {
    @Inject(method = "tryClaim", at = @At("HEAD"), cancellable = true, require = 1)
    private static void ppLegendaryDungeons$preventClaim(PokemonEntity pokemon, LivingEntity target,
                                                        @Coerce Object priority, int lease,
                                                        CallbackInfoReturnable<Boolean> callback) {
        if (FightOrFlightEncounterPolicy.ownsCombat(pokemon)) callback.setReturnValue(false);
    }
}
