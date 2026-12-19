package porker.pp_legendarydungeons.mixin.trades;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.TraderLlama;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import porker.pp_legendarydungeons.features.wtraders.CopperajahTrader;

@Mixin(TraderLlama.class)
abstract class TraderLlamaMixin {
    // Both the type check and the cast in maybeDespawn must resolve the same trader.
    @Redirect(method = {"isLeashedToWanderingTrader", "maybeDespawn", "doPlayerRide"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/animal/horse/TraderLlama;getLeashHolder()Lnet/minecraft/world/entity/Entity;"))
    private Entity ppLegendaryDungeons$traderForDespawnAndRiding(TraderLlama llama) {
        return CopperajahTrader.traderForLlama(llama.getLeashHolder());
    }
}
