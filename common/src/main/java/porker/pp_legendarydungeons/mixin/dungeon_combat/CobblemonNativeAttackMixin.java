package porker.pp_legendarydungeons.mixin.dungeon_combat;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.features.dungeon_combat.NativeDungeonCombat;
import porker.pp_legendarydungeons.features.dungeon_factions.DungeonFactionService;

@Mixin(PokemonEntity.class)
abstract class CobblemonNativeAttackMixin {
    @Inject(method = "customServerAiStep", at = @At("HEAD"))
    private void ppLegendaryDungeons$clearCompetingCombatMemories(CallbackInfo callback) {
        PokemonEntity self = (PokemonEntity) (Object) this;
        if (!ppLegendaryDungeons$isEnrolledWild(self) || self.isBattling() || self.isBusy() || self.getBeamMode() != 0) {
            return;
        }
        // The native controller never publishes either memory. Existing values belong to competing AI.
        var brain = self.getBrain();
        if (brain.checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.VALUE_PRESENT)) {
            brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
        }
        if (brain.checkMemory(MemoryModuleType.ANGRY_AT, MemoryStatus.VALUE_PRESENT)) {
            brain.eraseMemory(MemoryModuleType.ANGRY_AT);
        }
    }

    @org.spongepowered.asm.mixin.Unique
    private static boolean ppLegendaryDungeons$isEnrolledWild(PokemonEntity pokemon) {
        return pokemon.level() instanceof ServerLevel && pokemon.getOwnerUUID() == null
                && !pokemon.getPokemon().isPlayerOwned() && DungeonFactionService.isEnrolled(pokemon);
    }
    @Inject(method = "doHurtTarget", at = @At("HEAD"), cancellable = true)
    private void ppLegendaryDungeons$guardNativeAttack(Entity victim, CallbackInfoReturnable<Boolean> callback) {
        PokemonEntity self = (PokemonEntity) (Object) this;
        if (!ppLegendaryDungeons$isEnrolledWild(self)) return;
        var combat = NativeDungeonCombat.get(self);
        if (combat == null || !combat.isStriking()) callback.setReturnValue(false);
    }
}
